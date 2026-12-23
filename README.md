# Universal Optimize

Mod tối ưu hiệu năng tổng quát cho **Minecraft 1.18.2 Fabric** (Java 17).

- **Tên mod:** Universal Optimize
- **Author:** LuonarixMC
- **License:** All Rights Reserved
- **Phiên bản:** 1.4.0

## Tính năng

### 1. Idle tick fast-path cho BlockEntity
- **Hopper đang tắt** (`enabled=false`, không còn cooldown): bỏ qua tick vô ích nhưng đặt lại đúng
  `cooldownTime=0` và `tickedGameTime` như vanilla. Hopper bật lại hoạt động ngay tick kế tiếp.
- **Campfire rỗng / nguội**: bỏ qua tick không thay đổi trạng thái.
- **Bell rảnh** (không rung, không cộng hưởng, `ticks=0`): bỏ qua cả `clientTick` và `serverTick`.
- **Furnace/BlastFurnace/Smoker rảnh** (không cháy, tiến độ nấu = 0, thiếu nguyên liệu, thiếu nhiên
  liệu hoặc đầu ra đã đầy): bỏ qua `serverTick` không làm gì.
- **Brewing Stand rảnh** (không brew, không fuel, không bột lửa, trạng thái bình khớp cache):
  bỏ qua `serverTick` không làm gì.

### 2. Server tick và bộ nhớ
- **Giảm tần suất vật lý của ItemEntity/ExperienceOrb đang nằm yên** trên server: kiểm tra va chạm
  và di chuyển đầy đủ theo chu kỳ cấu hình (mặc định mỗi 4 tick). `pickupDelay`, tuổi, merge và việc
  người chơi nhặt đồ / hopper hút đồ vẫn hoạt động bình thường.
- **Giảm cấp phát bộ nhớ (GC)**:
  - Hopper: thay `IntStream`/lambda bằng vòng lặp trực tiếp; dùng `BlockPos.MutableBlockPos` theo
    luồng trong `getContainerAt` thay vì `new BlockPos` mỗi lần dò container.
  - Cache/tracking theo tick dùng `Long2ObjectOpenHashMap` của FastUtil (không box `Long`).
- **Gói tin BlockEntity**:
  - Bỏ `ClientboundBlockEntityDataPacket` có tag rỗng/null.
  - Bỏ gói dữ liệu BlockEntity trùng khớp hoàn toàn (cùng vị trí, loại, NBT) đã gửi trong cùng tick.
  - Cache nằm theo từng kết nối, được clear + trim mỗi tick, giới hạn 2048 mục/tick và xả khi
    người chơi ngắt kết nối hoặc server dừng; không có map static giữ tham chiếu người chơi/cấp độ.

### 3. Tối ưu render phía client
Tất cả culling đều có công tắc riêng và có thể tắt bằng `enabled=false` hoặc `entityCulling=false`:

- **Culling entity theo nhóm khoảng cách** (tọa độ tương đối so với camera):
  - `ItemEntity`: mặc định `48` block.
  - `ExperienceOrb`: mặc định `32` block.
  - `ArmorStand` / `Painting` / `ItemFrame`: mặc định `48` block.
  - Mob thường: mặc định `80` block; **miễn trừ người chơi, Ender Dragon và Wither**.
- **Culling bóng đổ**: bỏ render shadow khi xa hơn `24` block, khi entity không đứng trên mặt đất,
  hoặc khi mức sáng thô tại vị trí entity thấp hơn `4`.
- **Culling nameplate**: bỏ vẽ nameplate/nhãn tên khi xa hơn `32` block.
- **Tối ưu particle**:
  - Bỏ particle sinh ra xa hơn `32` block so với camera.
  - Giới hạn tối đa `200` particle mỗi tick; **miễn trừ particle nổ và boss**.
- **BlockEntityRenderer**:
  - Culling mặc định ở `64` block (`Beacon` và `End Gateway` luôn được giữ).
  - Nhóm phụ (rương, rương ender, shulker, bàn phù phép, đầu, chuông, spawner, lectern) culling ở
    `48` block.
  - Bỏ vẽ chữ trên `Sign` khi xa hơn `24` block nhưng vẫn giữ khung gỗ.
- **Enchantment glint**: bỏ hiệu ứng glint của vật phẩm rơi và giáp humanoid khi xa hơn `24` block.
- **Thời tiết nhanh (`fastWeather`)**: giảm bán kính quét cột mưa/tuyết của `LevelRenderer` từ 5/10
  xuống bán kính cấu hình (mặc định `3`, bật sẵn trong preset `aggressive`/`ultra`).
- **Overlay F3 (`f3Overlay`)**: khi màn hình F3 đang mở, vẽ bảng trạng thái cấu hình và thống kê gọn
  ở **góc dưới bên trái**. Overlay vẽ trực tiếp qua `HudRenderCallback` nên không phụ thuộc hay xung
  đột với BetterF3; có thể bật/tắt bằng mục **Overlay trạng thái F3** trong màn hình cấu hình.
- **LoD terrain renderer (`lodRenderer`)**:
  - Chunk trong bán kính `lodStartChunkDistance` (mặc định `5` chunk) render đầy đủ như bình thường.
  - Chunk xa hơn tới render distance của game (hoặc `lodMaxChunkDistance` nếu > 0) được thay bằng bề
    mặt heightmap gộp ô: mỗi chunk chia thành `lodResolution x lodResolution` quad (mặc định `2x2`,
    đặt `1` để chỉ còn 1 quad/chunk nhanh nhất). Màu lấy từ map color + biome tint của block mặt trên.
  - Section chunk đầy đủ ở xa bị ẩn khỏi đường vẽ (vanilla qua `setupRender`, Sodium 0.4.x qua lọc
    `RenderSectionManager.renderLayer` bằng reflection, không ghi đè pipeline của Sodium).
  - Cache heightmap theo chunk, dựng/cập nhật tối đa `lodMaxBuildsPerFrame` chunk mỗi frame (mặc định
    `4`), làm mới mỗi `lodRefreshSeconds` giây (mặc định `8`), mờ dần theo khoảng cách (`lodDistanceFade`).
  - Mặc định chỉ bật ở Overworld; bật `lodOtherDimensions` nếu muốn dùng ở Nether/End.
  - LoD giúp giữ terrain xa nhìn thấy được khi tăng render distance cao mà vẫn giảm mạnh số vertex/quad
    phải vẽ; dữ liệu chunk client vẫn cần được tải theo render distance của game.
- **Fast FPS stabilizer (`fpsStabilizer`)**:
  - Đo thời gian frame ở render thread, làm mượt EMA và quyết định mỗi `200 ms` (phản ứng trong
    khoảng 0.4 giây khi FPS tụt).
  - Khi FPS dưới `fpsStabilizerTarget` (mặc định `55`): tự động siết khoảng cách culling entity,
    particle, BER, nameplate, glint, shadow theo hệ số `runtimeDistanceScale` (tối thiểu
    `fpsStabilizerMinScale`%, mặc định `50%`) và đẩy LoD vào gần hơn tối đa tới 2 chunk render đầy đủ.
  - Khi FPS dư trên mục tiêu liên tục `fpsStabilizerRecoveryMs` (mặc định `2500 ms`), nới lại từ từ.
  - Không sửa render distance của game, không reload chunk, không ghi đè cấu hình người dùng.

## Preset

Có thể áp dụng nhanh trong màn hình cấu hình tại tab **Preset, thao tác & thống kê** bằng các nút
**Áp dụng** của preset `balanced`, `aggressive` hoặc `ultra`:

- **balanced** (mặc định): các giá trị an toàn nêu trên, `fastWeather=false`, LoD từ 5 chunk với
  2x2 ô, bộ ổn định FPS mục tiêu 55 FPS và culling tối thiểu 50%.
- **aggressive**: giảm khoảng cách render/culling, particle còn `150`/tick, `fastWeather=true`,
  bán kính thời tiết `2`, chu kỳ vật lý entity nằm yên `5` tick, LoD từ 4 chunk với 1x1 ô (1 quad/chunk),
  bộ ổn định FPS mục tiêu 50 FPS và culling tối thiểu 45%.
- **ultra**: giảm sâu hơn nữa các khoảng cách render, particle còn `120`/tick, bán kính thời tiết `1`,
  LoD từ 3 chunk với 1x1 ô, bộ ổn định FPS mục tiêu 45 FPS và culling tối thiểu 30%.

## Cấu hình

Có thể mở màn hình cấu hình trực tiếp trong **Mod Menu** (nhờ Cloth Config API) hoặc sửa file
`config/universaloptimize.json` được tạo tự động. Toàn bộ thao tác trước đây của lệnh đã được đưa vào
màn hình cấu hình; mod không đăng ký lệnh `/universaloptimize` nữa.

| Khoá | Mặc định | Ý nghĩa |
| --- | --- | --- |
| `enabled` | `true` | Công tắc tổng; `false` đưa mọi thứ về vanilla |
| `f3Overlay` | `true` | Hiển thị overlay trạng thái ở góc dưới bên trái khi mở F3 |
| `idleBlockEntityFastPaths` | `true` | Fast-path Hopper tắt / Campfire rỗng / Bell rảnh |
| `hopperAllocationOptimizations` | `true` | Giảm cấp phát trong HopperBlockEntity |
| `furnaceIdleFastPaths` | `true` | Fast-path lò nung/lò nướng/lò hun khói rảnh |
| `brewingStandIdleFastPaths` | `true` | Fast-path quầy pha chế rảnh |
| `idleEntityThrottle` | `true` | Giảm tần suất vật lý ItemEntity/ExperienceOrb đang nằm yên |
| `idleEntityThrottleInterval` | `4` | Chu kỳ tick đầy đủ cho entity nằm yên (2-20) |
| `dropEmptyBlockEntityPackets` | `true` | Bỏ gói dữ liệu BlockEntity rỗng |
| `deduplicateBlockEntityPackets` | `true` | Bỏ gói dữ liệu BlockEntity trùng trong cùng tick |
| `entityCulling` | `true` | Công tắc chung culling entity/nameplate/glint phía client |
| `itemEntityRenderDistance` | `48` | Khoảng cách render ItemEntity (0 = tắt) |
| `experienceOrbRenderDistance` | `32` | Khoảng cách render ExperienceOrb (0 = tắt) |
| `decorationEntityRenderDistance` | `48` | Khoảng cách render ArmorStand/Painting/ItemFrame (0 = tắt) |
| `mobEntityRenderDistance` | `80` | Khoảng cách render mob thường (0 = tắt) |
| `shadowRenderDistance` | `24` | Khoảng cách render bóng đổ (0 = tắt) |
| `shadowMinLight` | `4` | Ngưỡng sáng tối thiểu để vẽ bóng đổ (0 = tắt) |
| `nameplateRenderDistance` | `32` | Khoảng cách render nameplate (0 = tắt) |
| `particleOptimization` | `true` | Bật culling/giới hạn particle |
| `particleCullDistance` | `32` | Khoảng cách culling particle (0 = tắt) |
| `maxParticlesPerTick` | `200` | Số particle tối đa mỗi tick (0 = không giới hạn) |
| `blockEntityRenderDistance` | `64` | Khoảng cách culling BER (0 = tắt) |
| `secondaryBlockEntityRenderDistance` | `48` | Khoảng cách culling BER phụ (0 = tắt) |
| `signTextRenderDistance` | `24` | Khoảng cách vẽ chữ trên Sign (0 = tắt) |
| `enchantmentGlintDistance` | `24` | Khoảng cách vẽ enchantment glint (0 = tắt) |
| `fastWeather` | `false` | Giảm bán kính quét cột mưa/tuyết |
| `fastWeatherRadius` | `3` | Bán kính quét thời tiết khi bật fastWeather (1-10) |
| `lodRenderer` | `true` | Bật LoD terrain renderer cho chunk xa |
| `lodStartChunkDistance` | `5` | Bán kính chunk render đầy đủ trước khi dùng LoD (2-32) |
| `lodMaxChunkDistance` | `0` | Bán kính chunk tối đa cho LoD; 0 = theo render distance của game (0-64) |
| `lodResolution` | `2` | Số ô heightmap mỗi cạnh chunk (1-8); 1 = 1 quad/chunk |
| `lodRefreshSeconds` | `8` | Chu kỳ làm mới cache LoD (giây); 0 = chỉ dựng khi vào vùng |
| `lodMaxBuildsPerFrame` | `4` | Số chunk LoD dựng/làm mới tối đa mỗi frame (1-32) |
| `lodDistanceFade` | `true` | Làm mờ LoD về mép render distance |
| `lodOtherDimensions` | `false` | Cho phép LoD ở Nether/End |
| `fpsStabilizer` | `true` | Bật bộ ổn định FPS phản ứng nhanh |
| `fpsStabilizerTarget` | `55` | Mục tiêu FPS tối thiểu (20-240) |
| `fpsStabilizerMinScale` | `50` | Tỉ lệ culling tối thiểu khi FPS thấp (20-100%) |
| `fpsStabilizerRecoveryMs` | `2500` | Thời gian FPS dư trước khi nới lại (500-10000 ms) |
| `fpsStabilizerAdjustLod` | `true` | Cho phép bộ ổn định đẩy LoD vào gần hơn |

## Thao tác trong màn hình cấu hình

Mở **Mod Menu → Universal Optimize** (hoặc màn hình cấu hình của mod). Tab **Preset, thao tác &
thống kê** cung cấp:

- **Áp dụng preset** `balanced`, `aggressive`, `ultra` — áp dụng và lưu ngay, màn hình tự làm mới.
- **Đặt lại cấu hình về mặc định** — đưa mọi tuỳ chọn về mặc định và lưu ngay.
- **Đặt lại thống kê** — xoá các bộ đếm phiên hiện tại.
- **Đọc lại cấu hình từ đĩa** — đọc lại `config/universaloptimize.json` và làm mới màn hình.
- **Thống kê** — hiển thị các bộ đếm tick bỏ qua, entity skip, particle culled, BER skip, shadow skip,
  nameplate skip, packet bỏ qua.
- Toàn bộ tuỳ chọn cấu hình (tương đương thao tác đổi từng khoá trước đây) nằm ở các tab **Server và
  bộ nhớ**, **Render phía client** và **LoD renderer & bộ ổn định FPS**.

## Tương thích

- **Lithium:** mixin plugin tự bỏ qua `HopperBlockEntityMixin`, `CampfireBlockEntityMixin`,
  `AbstractFurnaceBlockEntityMixin` và `BrewingStandBlockEntityMixin` khi phát hiện Lithium để tránh
  hai lớp cùng tối ưu một luồng tick; các tối ưu khác vẫn chạy.
- **Sodium:** vẫn tận dụng toàn bộ pipeline chunk của Sodium. Khi LoD bật, mixin
  `SodiumRenderSectionManagerMixin` lọc bỏ `RenderSection` ngoài bán kính render đầy đủ khỏi danh sách
  vẽ bằng reflection (tự bỏ qua an toàn nếu cấu trúc Sodium khác); các mixin client khác chỉ chèn ở
  điểm culling entity/particle/weather với `require=0`, không sửa renderer của Sodium.
- **Iris:** không có mixin shader; các culling giữ nguyên đường vẽ shader hiện có.
- **Starlight:** không có mixin ánh sáng.
- **FerriteCore:** không có mixin NBT/tiết kiệm bộ nhớ trùng lặp.
- **Cloth Config API:** phụ thuộc bắt buộc để dựng màn hình cấu hình (`me.shedaniel.cloth:cloth-config-fabric`).
- **Mod Menu:** tuỳ chọn, dùng để mở màn hình cấu hình từ danh sách mod (`com.terraformersmc:modmenu`).

## Build

```bash
./gradlew compileJava
./gradlew build
```

Jar thành phẩm nằm ở `build/libs/universal-optimize-<version>.jar`.
