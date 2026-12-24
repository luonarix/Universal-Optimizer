# Universal Optimize

Mod tối ưu hiệu năng tổng quát cho **Minecraft Fabric**.

- **Tên mod:** Universal Optimize
- **Author:** LuonarixMC
- **License:** All Rights Reserved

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
- **LoD terrain renderer (`lodEnabled`, công tắc riêng)** — kiểu Distant Horizons:
  - Có công tắc bật/tắt riêng `lodEnabled` trong config và màn hình cấu hình; tắt chỉ tắt LoD,
    không ảnh hưởng các tối ưu khác. Trường cũ `lodRenderer` vẫn được đọc để tương thích.
  - **Guard bắt buộc:** LoD không bao giờ ẩn hay vẽ đè section/chunk vanilla đã được tải hoặc còn nằm
    trong render distance thực tế của game (`options.getEffectiveRenderDistance()`). Section vanilla
    chỉ bị ẩn khi nằm ngoài render distance thực tế và vùng LoD tương ứng đã có mesh.
  - **Khoảng cách LoD riêng:** toàn bộ render distance thực tế luôn render đầy đủ như bình thường; LoD
    bắt đầu ngay từ rìa render distance đó và kéo ra tới bán kính `lodMaxChunkDistance` (mặc định
    `128` chunk, nhận `2-1024`, độc lập hoàn toàn với render distance gốc của game). Renderer không
    còn giới hạn cứng số chunk/vùng LoD được vẽ hay cache chunk; mọi vùng đã dựng trong bán kính cấu
    hình đều được vẽ và chỉ bị tỉa khi vượt ra ngoài bán kính.
  - **Ba dải độ phân giải cố định theo khoảng cách:**
    - **Dải gần** rộng `lodNearBandChunks` chunk (mặc định `8`) ngay ngoài rìa render distance gốc:
      độ phân giải **3/4**, tức `12` ô mỗi chunk (ô khoảng `1,33` block).
    - **Dải giữa** rộng `lodMidBandChunks` chunk (mặc định `24`) tiếp theo: độ phân giải **1/2**, tức
      `8` ô mỗi chunk (`2` block mỗi ô).
    - **Dải xa** còn lại tới bán kính LoD: độ phân giải **1/8**, tức `2` ô mỗi chunk (`8` block mỗi ô).
    - Độ phân giải của mỗi vùng 4x4 chunk tính theo khoảng cách tâm vùng tới camera; vùng sát ranh giới
      dải lấy mẫu theo lưới của vùng kế bên nên vách nối liền mạch, không nứt giữa các dải.
  - **Dữ liệu cột và màu chủ đạo:** mỗi chunk lưu **16x16 cột** gồm độ cao mặt trên, màu chủ đạo mặt
    trên, màu vách và cờ chất lỏng. LoD **không dùng texture gốc của block** và không tra sprite theo
    từng loại block; mọi bề mặt chỉ tô **màu chủ đạo phẳng** bằng vertex color (theo biome tint khi
    có, ví dụ cỏ dùng chung màu xanh, mặt vách dùng màu đất). Nước/lava có mặt riêng thấp hơn 0,1
    block. GPU chỉ lấy mẫu một **texture trắng 1x1 dùng chung** cho toàn bộ LoD.
  - **Mesh vùng 4x4 chunk (64x64 block):** mỗi ô có mặt trên và **vách đứng** nối sang ô láng giềng
    thấp hơn (`lodVerticalWalls`), kể cả khi hai vùng kế bên dùng độ phân giải khác nhau, nên
    đồi/thung lũng liền mạch, không hở. Mỗi vùng là một **VBO tĩnh** dựng một lần, được **frustum cull**
    theo AABB và vẽ bằng `rendertype_solid` với texture trắng dùng chung cùng shader sương mờ.
  - **Chống nhấp nháy khi xoay/di chuyển:** vùng đang chờ dựng lại vẫn vẽ mesh cũ cho tới khi mesh mới
    thay thế; khi camera đổi chunk chỉ đánh dấu các vùng thực sự đổi trạng thái cắt theo render
    distance hoặc đổi dải độ phân giải, không dựng lại toàn bộ vành đai.
  - **Shader + hoà sương mờ** (`lodFogBlend`): mở rộng vùng sương của shader tới hết bán kính LoD
    để terrain xa mờ dần vào màu sương đường chân trời thay vì bị cắt ngang.
  - Section chunk đầy đủ ở xa bị ẩn khỏi đường vẽ (vanilla qua `setupRender`, Sodium 0.4.x qua lọc
    `RenderSectionManager.renderLayer` bằng reflection, không ghi đè pipeline của Sodium).
  - **Giữ dữ liệu đã dựng trong bộ nhớ** khi chunk bị dỡ; dữ liệu ngoài bán kính LoD + 4 bị tỉa dần
    nên terrain đã thấy vẫn còn khi bay trong vùng.
  - **Tải gần trước, xa sau:** dữ liệu cột, mesh vùng và yêu cầu đọc file vùng đều ưu tiên gần camera
    trước nên terrain quanh người chơi hiện liền mạch trước; ô không có dữ liệu láng giềng không dựng
    vách giả để tránh các "bức tường" cao đột ngột ở rìa vùng dữ liệu. File vùng đang mở được giữ
    trong bộ nhớ đệm (tối đa 16 file) để đọc nhanh hơn trên thiết bị di động.
  - **Đọc file thế giới đơn** (`lodLoadWorldCache`, mặc định bật): ở singleplayer, một nhóm luồng nền
    đọc các chunk đã khám phá từ `region/r.x.z.mca` (Overworld/Nether/End/dimension mod) và trích block
    mặt trên để lấp terrain ngoài render distance của game; kết quả được chuyển sang dữ liệu cột/mesh
    trên render thread có ngân sách mỗi tick. Số luồng do `lodWorkerThreads` quyết định (mặc định `0`
    = tự động dùng nửa số nhân CPU, giới hạn `1-4`; có thể đặt `1-8`), mỗi luồng tự giữ bộ đệm
    `RegionFile` riêng nên không chia sẻ handle giữa các luồng. Ở multiplayer không đọc file, chỉ dùng
    dữ liệu chunk đã tải/đã thấy.
  - **Tách khỏi render():** toàn bộ cập nhật cache, đọc file vùng và dựng mesh VBO chạy trong tick
    client (có ngân sách), còn `render()` chỉ frustum-cull và vẽ các VBO đã dựng sẵn. Mỗi tick dựng tối
    đa `lodMaxBuildsPerFrame` cột chunk (mặc định `4`) và `lodMaxMeshBuildsPerTick` mesh vùng (mặc định
    `2`, `1-8`), đọc tối đa `128` kết quả file và `512` yêu cầu đọc mới; cache cột chunk được làm mới
    mỗi `lodRefreshSeconds` giây (mặc định `8`, `0` = chỉ dựng khi vào vùng). Mọi lỗi đọc/parse một
    chunk hoặc một vùng đều được bắt và bỏ qua an toàn. Khi rời world, đổi dimension hoặc tắt LoD, toàn
    bộ VBO và cache LoD được đóng và xoá.
  - Mặc định chỉ bật ở Overworld; bật `lodOtherDimensions` nếu muốn dùng ở Nether/End.
  - Giới hạn: dữ liệu LoD là bề mặt trên cùng của mỗi cột (không có hang/overhang dưới lòng đất), và
    tại multiplayer phần ngoài render distance chỉ hiện với các chunk đã từng được tải.
- **Fast FPS stabilizer (`fpsStabilizer`)**:
  - Đo thời gian frame ở render thread, làm mượt EMA và quyết định mỗi `200 ms` (phản ứng trong
    khoảng 0.4 giây khi FPS tụt).
  - Khi FPS dưới `fpsStabilizerTarget` (mặc định `55`): tự động siết khoảng cách culling entity,
    particle, BER, nameplate, glint, shadow theo hệ số `runtimeDistanceScale` (tối thiểu
    `fpsStabilizerMinScale`%, mặc định `50%`).
  - Khi FPS dư trên mục tiêu liên tục `fpsStabilizerRecoveryMs` (mặc định `2500 ms`), nới lại từ từ.
  - Không sửa render distance của game, không reload chunk, không ghi đè cấu hình người dùng.

## Preset

Có thể áp dụng nhanh trong màn hình cấu hình tại tab **Preset, thao tác & thống kê** bằng các nút
**Áp dụng** của preset `balanced`, `aggressive` hoặc `ultra`:

- **balanced** (mặc định): các giá trị an toàn nêu trên, `fastWeather=false`, LoD kiểu Distant Horizons
  từ rìa render distance gốc tới bán kính riêng `128` chunk (dải gần `8` chunk ở 3/4, dải giữa `24`
  chunk ở 1/2, còn lại ở 1/8; màu chủ đạo phẳng, bật vách/fog/đọc file thế giới), bộ ổn định FPS mục
  tiêu 55 FPS và culling tối thiểu 50%.
- **aggressive**: culling mạnh hơn, particle còn `150`/tick, `fastWeather=true`, bán kính thời tiết
  `2`, chu kỳ vật lý entity nằm yên `5` tick, LoD từ rìa render distance gốc tới bán kính riêng `128`
  chunk với dải gần/giữa `8`/`24` chunk và màu chủ đạo phẳng, bộ ổn định FPS mục tiêu 50 FPS và
  culling tối thiểu 45%.
- **ultra**: giảm sâu hơn nữa các khoảng cách render, particle còn `120`/tick, bán kính thời tiết `1`,
  LoD từ rìa render distance gốc tới bán kính riêng `128` chunk với dải gần/giữa `8`/`24` chunk và màu
  chủ đạo phẳng, bộ ổn định FPS mục tiêu 45 FPS và culling tối thiểu 30%.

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
| `lodEnabled` | `true` | Công tắc bật/tắt LoD độc lập (trường cũ `lodRenderer` được đồng bộ) |
| `lodStartChunkDistance` | `5` | Trường cũ giữ tương thích; LoD luôn bắt đầu từ rìa render distance gốc |
| `lodMaxChunkDistance` | `128` | Bán kính render LoD riêng, độc lập render distance gốc (2-1024) |
| `lodNearBandChunks` | `8` | Số chunk ngay ngoài render distance gốc dùng độ phân giải 3/4 (12 ô/chunk) (1-64) |
| `lodMidBandChunks` | `24` | Số chunk tiếp theo dùng độ phân giải 1/2 (8 ô/chunk) (1-256); ngoài dải này dùng 1/8 |
| `lodVerticalWalls` | `true` | Dựng vách đứng nối các ô lệch độ cao |
| `lodFogBlend` | `true` | Hoà LoD xa vào màu sương mờ theo khoảng cách |
| `lodLoadWorldCache` | `true` | Đọc chunk đã khám phá từ file vùng ở thế giới đơn (luồng nền) |
| `lodWorkerThreads` | `0` | Số luồng nền đọc file vùng cho LoD (1-8); 0 = tự động (nửa số nhân CPU, 1-4) |
| `lodRefreshSeconds` | `8` | Chu kỳ làm mới dữ liệu cột chunk đang tải (giây); 0 = chỉ dựng khi vào vùng |
| `lodMaxBuildsPerFrame` | `4` | Ngân sách cập nhật dữ liệu cột chunk mỗi tick (1-16) |
| `lodMaxMeshBuildsPerTick` | `2` | Ngân sách dựng mesh vùng LoD mỗi tick (1-8) |
| `lodOtherDimensions` | `false` | Cho phép LoD ở Nether/End |
| `fpsStabilizer` | `true` | Bật bộ ổn định FPS phản ứng nhanh |
| `fpsStabilizerTarget` | `55` | Mục tiêu FPS tối thiểu (20-240) |
| `fpsStabilizerMinScale` | `50` | Tỉ lệ culling tối thiểu khi FPS thấp (20-100%) |
| `fpsStabilizerRecoveryMs` | `2500` | Thời gian FPS dư trước khi nới lại (500-10000 ms) |
| `fpsStabilizerAdjustLod` | `true` | Trường cũ giữ tương thích; LoD luôn bắt đầu từ rìa render distance gốc |

## Thao tác trong màn hình cấu hình

Mở **Mod Menu → Universal Optimize** (hoặc màn hình cấu hình của mod). Tab **Preset, thao tác &
thống kê** cung cấp:

- **Áp dụng preset** `balanced`, `aggressive`, `ultra` — áp dụng và lưu ngay, màn hình tự làm mới.
- **Đặt lại cấu hình về mặc định** — đưa mọi tuỳ chọn về mặc định và lưu ngay.
- **Đặt lại thống kê** — xoá các bộ đếm phiên hiện tại.
- **Đọc lại cấu hình từ đĩa** — đọc lại `config/universaloptimize.json` và làm mới màn hình.
- **Thống kê** — hiển thị các bộ đếm tick bỏ qua, entity skip, particle culled, BER skip, shadow skip,
  nameplate skip, packet bỏ qua, số vùng LoD đã dựng và số chunk LoD đọc từ file vùng.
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
- **Iris:** không có mixin shader; LoD vẽ bằng shader lõi `rendertype_solid` của game nên vẫn hoạt
  động khi Iris bật, còn màu sương/ánh sáng có thể khác đôi chút nếu dùng shader pack tuỳ biến.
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
