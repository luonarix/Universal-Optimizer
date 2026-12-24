package dev.luonarix.universaloptimize.client;

import dev.luonarix.universaloptimize.OptimizeConfig;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.material.Material;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Đọc nền dữ liệu bề mặt chunk từ các file vùng ({@code region/r.x.z.mca}) của thế giới đơn.
 *
 * <p>Luồng nền chỉ đọc NBT và trích ra block trên cùng của từng cột; việc đổi sang màu/texture
 * được thực hiện trên render thread với ngân sách mỗi frame. Nhờ vậy LoD có thể hiển thị cả
 * phần thế giới đã khám phá nằm ngoài render distance của game giống Distant Horizons, trong khi
 * multiplayer vẫn dùng cache chunk đã tải trong bộ nhớ.</p>
 */
final class LodWorldCache {
    private static final int MAX_QUEUE = 8192;
    private static final int BATCH_SIZE = 16;
    private static final int MAX_OPEN_REGIONS = 16;

    private final Path regionDir;
    private final ConcurrentLinkedQueue<Request> requests = new ConcurrentLinkedQueue<>();
    private final Set<Long> queued = ConcurrentHashMap.newKeySet();
    private final Set<Long> absent = ConcurrentHashMap.newKeySet();
    private final ConcurrentLinkedQueue<Result> results = new ConcurrentLinkedQueue<>();
    private final List<Thread> workers = new ArrayList<>();
    private volatile int generation;
    private volatile boolean running = true;

    LodWorldCache(Path regionDir) {
        this.regionDir = regionDir;
        int threads = resolveWorkerCount();
        for (int i = 0; i < threads; i++) {
            Thread worker = new Thread(
                this::runWorker,
                "UniversalOptimize-LoD-Cache-" + (i + 1)
            );
            worker.setDaemon(true);
            workers.add(worker);
            worker.start();
        }
    }

    static int resolveWorkerCount() {
        int configured = OptimizeConfig.lodWorkerThreads;
        if (configured > 0) {
            return Math.max(1, Math.min(8, configured));
        }
        int cores = Runtime.getRuntime().availableProcessors();
        return Math.max(1, Math.min(4, Math.max(1, cores) / 2));
    }

    synchronized void beginGeneration(int newGeneration) {
        generation = newGeneration;
        requests.clear();
        queued.clear();
        results.clear();
    }

    synchronized int generation() {
        return generation;
    }

    /**
     * Đưa một yêu cầu đọc vào hàng đợi.
     *
     * @return 1 nếu đã thêm mới, 0 nếu chunk đã có trong hàng đợi/đã đánh dấu không có,
     *         -1 nếu hàng đợi đã đầy (nên thử lại sau).
     */
    int request(int chunkX, int chunkZ, int requestGeneration) {
        if (!running || requestGeneration != generation) {
            return 0;
        }
        long key = ChunkPos.asLong(chunkX, chunkZ);
        if (absent.contains(key)) {
            return 0;
        }
        if (queued.contains(key)) {
            return 0;
        }
        if (queued.size() >= MAX_QUEUE) {
            return -1;
        }
        if (queued.add(key)) {
            requests.add(new Request(key, chunkX, chunkZ, requestGeneration));
            return 1;
        }
        return 0;
    }

    Result pollResult() {
        return results.poll();
    }

    int resultCount() {
        return results.size();
    }

    int queuedCount() {
        return queued.size();
    }

    int absentCount() {
        return absent.size();
    }

    boolean isAbsent(long key) {
        return absent.contains(key);
    }

    void close() {
        running = false;
        requests.clear();
        queued.clear();
        results.clear();
        for (Thread worker : workers) {
            worker.interrupt();
        }
    }

    private void runWorker() {
        Map<Long, RegionFile> openRegions = new LinkedHashMap<>(16, 0.75F, true);
        try {
            while (running) {
                try {
                    Request first = requests.poll();
                    if (first == null) {
                        Thread.sleep(25L);
                        continue;
                    }
                    List<Request> batch = new ArrayList<>(BATCH_SIZE);
                    if (first.generation == generation) {
                        batch.add(first);
                    } else {
                        queued.remove(first.key);
                    }
                    for (int i = 1; i < BATCH_SIZE; i++) {
                        Request next = requests.poll();
                        if (next == null) {
                            break;
                        }
                        if (next.generation == generation) {
                            batch.add(next);
                        } else {
                            queued.remove(next.key);
                        }
                    }
                    if (batch.isEmpty()) {
                        continue;
                    }
                    while (running && results.size() >= 1024) {
                        Thread.sleep(10L);
                    }
                    if (!running) {
                        break;
                    }
                    processBatch(batch, openRegions);
                    for (Request request : batch) {
                        queued.remove(request.key);
                    }
                } catch (InterruptedException interrupted) {
                    if (!running) {
                        break;
                    }
                } catch (Throwable throwable) {
                    // Lỗi đọc một vùng không được làm chết luồng nền của cả phiên chơi.
                }
            }
        } finally {
            closeOpenRegions(openRegions);
        }
    }

    private static void closeOpenRegions(Map<Long, RegionFile> openRegions) {
        Iterator<Map.Entry<Long, RegionFile>> iterator = openRegions.entrySet().iterator();
        while (iterator.hasNext()) {
            RegionFile regionFile = iterator.next().getValue();
            try {
                regionFile.close();
            } catch (Throwable throwable) {
                // ignore
            }
            iterator.remove();
        }
    }

    private RegionFile openRegion(
        Map<Long, RegionFile> openRegions,
        long regionKey,
        Path file
    ) throws IOException {
        RegionFile existing = openRegions.get(regionKey);
        if (existing != null) {
            return existing;
        }
        if (openRegions.size() >= MAX_OPEN_REGIONS) {
            Iterator<Map.Entry<Long, RegionFile>> iterator = openRegions.entrySet().iterator();
            if (iterator.hasNext()) {
                RegionFile oldest = iterator.next().getValue();
                iterator.remove();
                try {
                    oldest.close();
                } catch (Throwable throwable) {
                    // ignore
                }
            }
        }
        RegionFile opened = new RegionFile(file, regionDir, true);
        openRegions.put(regionKey, opened);
        return opened;
    }

    private void processBatch(List<Request> batch, Map<Long, RegionFile> openRegions) {
        Map<Long, List<Request>> byRegion = new HashMap<>();
        for (Request request : batch) {
            if (request.generation != generation) {
                continue;
            }
            int regionX = request.chunkX >> 5;
            int regionZ = request.chunkZ >> 5;
            long regionKey = ChunkPos.asLong(regionX, regionZ);
            byRegion.computeIfAbsent(regionKey, ignored -> new ArrayList<>()).add(request);
        }
        for (Map.Entry<Long, List<Request>> entry : byRegion.entrySet()) {
            int regionX = ChunkPos.getX(entry.getKey());
            int regionZ = ChunkPos.getZ(entry.getKey());
            Path file = regionDir.resolve("r." + regionX + "." + regionZ + ".mca");
            List<Request> group = entry.getValue();
            if (!Files.isRegularFile(file)) {
                for (Request request : group) {
                    markAbsent(request);
                }
                continue;
            }
            try {
                RegionFile regionFile = openRegion(openRegions, entry.getKey(), file);
                for (Request request : group) {
                    if (!running || request.generation != generation) {
                        continue;
                    }
                    readChunk(regionFile, request);
                }
            } catch (Throwable throwable) {
                // Bỏ qua vùng hỏng hoặc đang bị game ghi; sẽ thử lại khi người chơi quay lại.
                RegionFile broken = openRegions.remove(entry.getKey());
                if (broken != null) {
                    try {
                        broken.close();
                    } catch (Throwable ignored) {
                        // ignore
                    }
                }
            }
        }
    }

    private void markAbsent(Request request) {
        if (running && request.generation == generation) {
            absent.add(request.key);
        }
    }

    private void readChunk(RegionFile regionFile, Request request) {
        ChunkPos pos = new ChunkPos(request.chunkX, request.chunkZ);
        try {
            if (!regionFile.hasChunk(pos)) {
                markAbsent(request);
                return;
            }
            try (DataInputStream input = regionFile.getChunkDataInputStream(pos)) {
                if (input == null) {
                    markAbsent(request);
                    return;
                }
                CompoundTag root = NbtIo.read(input);
                if (root == null) {
                    markAbsent(request);
                    return;
                }
                Result result = parseChunk(root, request.chunkX, request.chunkZ, request.generation);
                if (result != null && running && request.generation == generation) {
                    results.add(result);
                }
            }
        } catch (IOException | RuntimeException exception) {
            // Chunk đơn lẻ lỗi hoặc hỏng: đánh dấu bỏ qua để không đọc lại mỗi frame.
            markAbsent(request);
        }
    }

    private static Result parseChunk(CompoundTag root, int chunkX, int chunkZ, int generation) {
        CompoundTag chunk = root.contains("Level", 10) ? root.getCompound("Level") : root;
        ListTag sectionsTag = chunk.getList("sections", 10);
        if (sectionsTag == null || sectionsTag.size() == 0) {
            return null;
        }
        List<Section> sections = new ArrayList<>();
        for (int i = 0; i < sectionsTag.size(); i++) {
            CompoundTag sectionTag = sectionsTag.getCompound(i);
            if (!sectionTag.contains("block_states", 10)) {
                continue;
            }
            Section section = parseSection(sectionTag);
            if (section != null) {
                sections.add(section);
            }
        }
        if (sections.isEmpty()) {
            return null;
        }
        sections.sort((a, b) -> Integer.compare(b.sectionY, a.sectionY));

        short[] topY = new short[LodChunkData.COUNT];
        int[] stateIds = new int[LodChunkData.COUNT];
        java.util.Arrays.fill(topY, Short.MIN_VALUE);
        java.util.Arrays.fill(stateIds, -1);
        boolean[] filled = new boolean[LodChunkData.COUNT];
        int remaining = LodChunkData.COUNT;

        for (Section section : sections) {
            if (remaining <= 0) {
                break;
            }
            if (!section.hasAccepted) {
                continue;
            }
            int baseY = section.sectionY << 4;
            for (int z = 0; z < 16 && remaining > 0; z++) {
                for (int x = 0; x < 16 && remaining > 0; x++) {
                    int column = (z << 4) | x;
                    if (filled[column]) {
                        continue;
                    }
                    for (int y = 15; y >= 0; y--) {
                        int paletteIndex = section.paletteIndex(x, y, z);
                        if (paletteIndex < 0 || paletteIndex >= section.accepted.length) {
                            continue;
                        }
                        if (!section.accepted[paletteIndex]) {
                            continue;
                        }
                        topY[column] = (short) (baseY + y);
                        stateIds[column] = section.stateIds[paletteIndex];
                        filled[column] = true;
                        remaining--;
                        break;
                    }
                }
            }
        }
        if (remaining == LodChunkData.COUNT) {
            return null;
        }
        return new Result(chunkX, chunkZ, topY, stateIds, generation);
    }

    private static Section parseSection(CompoundTag sectionTag) {
        int sectionY = sectionTag.getByte("Y");
        if (sectionY < -4 || sectionY > 24) {
            return null;
        }
        CompoundTag blockStates = sectionTag.getCompound("block_states");
        ListTag palette = blockStates.getList("palette", 10);
        if (palette == null || palette.size() == 0) {
            return null;
        }
        int paletteSize = palette.size();
        int[] stateIds = new int[paletteSize];
        boolean[] accepted = new boolean[paletteSize];
        boolean hasAccepted = false;
        for (int i = 0; i < paletteSize; i++) {
            CompoundTag entry = palette.getCompound(i);
            String name = entry.getString("Name");
            BlockState state;
            try {
                state = Registry.BLOCK.get(new ResourceLocation(name)).defaultBlockState();
            } catch (Throwable throwable) {
                state = Blocks.AIR.defaultBlockState();
            }
            int id = Block.getId(state);
            stateIds[i] = id;
            boolean ok = false;
            try {
                Material material = state.getMaterial();
                ok = !state.isAir() && (material.isSolid() || material.isLiquid());
            } catch (Throwable throwable) {
                ok = false;
            }
            accepted[i] = ok;
            hasAccepted |= ok;
        }
        if (!hasAccepted) {
            return null;
        }
        Section section = new Section();
        section.sectionY = sectionY;
        section.stateIds = stateIds;
        section.accepted = accepted;
        section.hasAccepted = true;
        section.paletteSize = paletteSize;
        if (paletteSize > 1) {
            section.bits = Math.max(4, Mth.ceillog2(paletteSize));
            section.valuesPerLong = 64 / section.bits;
            section.mask = (1L << section.bits) - 1L;
            section.data = blockStates.getLongArray("data");
            if (section.data == null || section.data.length == 0) {
                return null;
            }
        }
        return section;
    }

    private static final class Request {
        final long key;
        final int chunkX;
        final int chunkZ;
        final int generation;

        Request(long key, int chunkX, int chunkZ, int generation) {
            this.key = key;
            this.chunkX = chunkX;
            this.chunkZ = chunkZ;
            this.generation = generation;
        }
    }

    private static final class Section {
        int sectionY;
        int[] stateIds;
        boolean[] accepted;
        boolean hasAccepted;
        int paletteSize;
        int bits;
        int valuesPerLong;
        long mask;
        long[] data;

        int paletteIndex(int x, int y, int z) {
            if (paletteSize == 1) {
                return 0;
            }
            int index = (y << 8) | (z << 4) | x;
            int longIndex = index / valuesPerLong;
            if (data == null || longIndex >= data.length) {
                return -1;
            }
            int offset = (index - longIndex * valuesPerLong) * bits;
            return (int) ((data[longIndex] >>> offset) & mask);
        }
    }

    static final class Result {
        final int chunkX;
        final int chunkZ;
        final short[] topY;
        final int[] stateIds;
        final int generation;

        Result(int chunkX, int chunkZ, short[] topY, int[] stateIds, int generation) {
            this.chunkX = chunkX;
            this.chunkZ = chunkZ;
            this.topY = topY;
            this.stateIds = stateIds;
            this.generation = generation;
        }
    }
}
