# BusMovie — Ứng dụng xem phim Android Mobile & Android TV (VSMOV + Media3)

Ứng dụng xem phim tiếng Việt xây dựng bằng **Kotlin native**, **Gradle Kotlin DSL**, chia sẻ chung tầng mạng (Retrofit + OkHttp + Kotlinx Serialization), cơ sở dữ liệu cục bộ (**Room** + **DataStore**) và trình phát (**Jetpack Media3 / ExoPlayer**) cho cả:
- **Điện thoại / Máy tính bảng Android**: Jetpack Compose Material 3, cảm ứng, toàn màn hình ngang khi phát, Picture-in-Picture (Android 8.0+).
- **Android TV Box / Google TV / AOSP TV Box**: Compose for TV (`androidx.tv:tv-material:1.0.0`), tự nhận diện TV chính hãng và AOSP TV Box không có màn hình cảm ứng (`!FEATURE_TOUCHSCREEN`), tối ưu bố cục 10-foot vùng an toàn overscan, điều khiển 100% bằng D-pad + nút OK + phím media/CH+/−, kèm nút **Bỏ qua giới thiệu (OK)** / **Bỏ qua quảng cáo** và tùy chọn **Tự động bỏ qua giới thiệu**.

---

## 1. Tài liệu tích hợp API VSMOV đã xác minh thực tế

- **Base URL**: `https://vsmov.com/api/`
- **Tài liệu gốc**: `https://vsmov.com/api-document`
- **Phương thức**: `GET`, trả về `application/json`, UTF-8, không yêu cầu token.

### Các endpoint & tham số đã kiểm tra trực tiếp

| Chức năng | Endpoint & Tham số đã xác minh | Ghi chú cấu trúc JSON thực tế |
|---|---|---|
| Phim mới cập nhật | `GET danh-sach/phim-moi-cap-nhat?page={page}` | `{ status: true, items: [...], pathImage?, pagination: { totalItems, totalItemsPerPage, currentPage, totalPages } }` |
| Phim lẻ | `GET danh-sach/phim-le?page={page}&limit={limit}` | Trả danh sách phim lẻ; server bỏ qua query `category`/`country`/`year` nếu gắn chung |
| Phim bộ | `GET danh-sach/phim-bo?page={page}&limit={limit}` | Trả danh sách phim bộ phân trang |
| Tìm kiếm | `GET tim-kiem?keyword={q}&page={page}&limit={limit}` | `totalItemsPerPage` có thể trả về dạng chuỗi (`"5"`) hoặc số nguyên |
| Danh sách thể loại | `GET the-loai` | `{ status: "success", data: { items: [{ _id: Int, name, slug }] } }` |
| Phim theo thể loại | `GET the-loai/{slug}?page={page}&limit={limit}` | `{ status: true, items: [...], pagination: {...} }` |
| Danh sách quốc gia | `GET quoc-gia` | `{ status: "success", data: { items: [{ _id: Int, name, slug }] } }` |
| Phim theo quốc gia | `GET quoc-gia/{slug}?page={page}&limit={limit}` | `{ status: true, items: [...], pagination: {...} }` |
| Danh sách năm | `GET nam` | `{ status: "success", data: { items: [{ _id: String, name, slug }] } }` |
| Phim theo năm | `GET nam/{year}?page={page}&limit={limit}` | `{ status: true, items: [...], pagination: {...} }` |
| Chi tiết phim & tập | `GET phim/{slug}` | `{ status: true, msg, movie: {...}, episodes: [{ server_name, server_data: [{ name, slug, filename, link_embed, ... }] }] }` |

### Các điểm đặc thù đã xử lý trong `VsmovMapper` & `VsmovDtos`
1. **Kiểu dữ liệu không đồng nhất**: `status` có thể là `true` (Boolean) hoặc `"success"` (String); `_id` có thể là `Int` hoặc `String`; `totalItemsPerPage` có thể là `Int` hoặc `String`.
2. **Đảo chiều ảnh thực tế trên VSMOV**: Kiểm tra kích thước ảnh thực tế cho thấy `thumb_url` có kích thước **500×750** (poster dọc 2:3), còn `poster_url` có kích thước **500×281** (backdrop ngang 16:9). Mapper ánh xạ `thumb_url` → `portraitPosterUrl` và `poster_url` → `landscapeBackdropUrl` (có fallback qua lại và chuẩn hóa URL tương đối với `https://vsmov.com`).
3. **Chuẩn hóa `server_name`**: API trả về chuỗi có ký tự xuống dòng và khoảng trắng thừa (ví dụ `"Vietsub\r\n                        #1"`), được chuẩn hóa khoảng trắng và phân loại `AudioVersion` (`Vietsub`, `Thuyết minh`, `Lồng tiếng`, `Khác`).
4. **Tách luồng HLS gốc từ `streamvsmov.com` cho Media3 ExoPlayer (không cần Android WebView hay GeckoView)**:
   - Chỉ đưa URL media trực tiếp đã xác minh (`DirectStream`: ưu tiên **HLS `.m3u8` > DASH `.mpd` > MP4**) vào ExoPlayer.
   - Hiện tại API công khai của VSMOV trả về `link_embed` (`https://v*.streamvsmov.com/video/...`) hoặc `null`. Trước khi cần tới WebView, app tự động chạy `VsmovEmbedResolver` (có retry tự động) để trích xuất playlist HLS gốc (`master.m3u8` hoặc `signedMasterUrl`), phụ đề `.vtt`, kèm `Referer`/`Origin` và bộ lọc `PngMaskedTsDataSource` (tự bóc phần đầu PNG giả trên các phân đoạn MPEG-TS `.png` để Media3 giải mã phần cứng trực tiếp trên **ExoPlayer**, tiêu tốn dưới ~90 MB RAM khi phát 1080p và không khởi tạo bất kỳ WebView/GeckoView nào).
   - Trình phát **System WebView (`EmbedWebPlayer`)** chỉ đóng vai trò fallback cho các nguồn nhúng ngoài hệ `streamvsmov.com` (nếu thiết bị không có Android WebView, app báo lỗi nhẹ nhàng mà không crash). Hỗ trợ tự động phát, chặn quảng cáo/tracker bên thứ ba (`EmbedUrlPolicy`), giữ D-pad/remote TV hoạt động đầy đủ (Play/Pause, tua ±10s/±30s, bỏ qua giới thiệu / quảng cáo bằng nút OK, chuyển tập qua CH+/−, đổi server, nút Back, `keepScreenOn`, lưu tiến độ vào Room).

### Nguồn phim dự phòng KKPhim (`https://phimapi.com/`)
- **Base URL**: `https://phimapi.com/` (CDN ảnh: `https://phimimg.com` qua `data.APP_DOMAIN_CDN_IMAGE`).
- **Tài liệu gốc**: `https://kkphim.com/api-document`.
- **Khác biệt ảnh đã kiểm chứng bằng header WebP**: Ngược với VSMOV, trên KKPhim **`poster_url` là poster dọc `500×750`** và **`thumb_url` là backdrop ngang `780×438`**. `KkphimMapper` tách biệt hoàn toàn với `VsmovMapper` để đảm bảo tỷ lệ ảnh đúng trên cả hai nguồn.
- **Endpoint hỗ trợ đa tiêu chí**: `danh-sach/phim-moi-cap-nhat`, `v1/api/danh-sach/{phim-le|phim-bo|hoat-hinh}`, `v1/api/tim-kiem`, `v1/api/the-loai/{slug}`, `v1/api/quoc-gia/{slug}`, `v1/api/nam/{year}`, `the-loai`, `quoc-gia`, `phim/{slug}`.
- **Cơ chế chuyển nguồn tự động (`SourceFailoverController` + `MovieRepository`)**:
  - Hỗ trợ 4 chế độ trong **Cài đặt → Nguồn phim**: **Tự động (VSMOV → KKPhim)** *(mặc định)*, **Ưu tiên KKPhim (dự phòng VSMOV)**, **Chỉ VSMOV**, **Chỉ KKPhim**.
  - Khi nguồn chính gặp sự cố (`IOException`, HTTP `5xx`, `403`, `429`, `520–526`), circuit breaker kích hoạt cooldown `120s` để các request song song ở Trang chủ chuyển thẳng sang KKPhim mà không phải chờ timeout từng mục. Lỗi `404` trên 1 phim đơn lẻ không kích hoạt cooldown.
  - Khi mở chi tiết phim (`getMovieDetail`) bằng slug từ VSMOV có hậu tố số (ví dụ `avengers-4-hoi-ket-178544376755563`) mà phải chuyển sang KKPhim, app tự tách hậu tố số (`KkphimSlugMapper.stripNumericIdSuffix`) và tìm kiếm dự phòng theo từ khóa để lấy đúng phim & tập phát.
  - Huy hiệu nguồn đang dùng (`VSMOV` / `KKPhim` / `Dự phòng: KKPhim`) hiển thị trực tiếp ở **Trang chủ** và **Cài đặt** (cả Mobile lẫn Android TV).
  - Các tập KKPhim trả `link_m3u8` được phát trực tiếp trên **Media3 ExoPlayer** kèm `fallbackEmbedUrl = link_embed` (`https://player.phimapi.com/player/?url=...`).

---

## 2. Kiến trúc & tính năng chính

- **Phát 4K & Giảm gián đoạn theo đường truyền**:
  - Mặc định chọn **Tự động (ABR)** dùng `AdaptiveTrackSelection.Factory(8s, 15s, 15s, 0.72f)` kết hợp `DefaultBandwidthMeter` (`resetOnNetworkTypeChange = true`) để hạ bitrate nhanh trước khi hụt buffer và tăng mượt khi mạng ổn định.
  - Tách riêng `OkHttpClient` cho API (có cache đĩa 20 MB) và cho luồng video (`ConnectionPool(10, 5, MINUTES)`, `pingInterval(30s)`, `Dispatcher` riêng) để tải ảnh/API không tranh chấp băng thông với phân đoạn video, kèm `DefaultLoadErrorHandlingPolicy(3)` tự thử lại phân đoạn lỗi tạm thời.
  - Hỗ trợ tùy chọn **Giới hạn chất lượng (Tự động / Tối đa 1080p / Tiết kiệm 720p)** và **Tự động giới hạn 720p trên mạng di động/đo lưu lượng**, tự cập nhật theo thời gian thực khi đổi từ Wi-Fi sang 4G/5G và hiển thị trực tiếp loại mạng (`LAN` / `Wi-Fi` / `Di động`) + độ phân giải đang phát ngay trên trình phát.
  - **Không suy đoán 4K từ tên phim hay nhãn API**: tùy chọn `4K (2160p)` chỉ xuất hiện khi ExoPlayer xác nhận luồng thực sự có track `>= 2160p` **và** `DeviceCapabilityInspector` xác nhận thiết bị có bộ giải mã phần cứng 4K (`HEVC` / `AVC` / `VP9` / `AV1`).
  - Tự động hạ xuống tối đa `1080p` nếu decoder 4K báo lỗi phần cứng và hiển thị chất lượng đang phát.
  - Hồ sơ bộ đệm (`BufferConfigProvider`) có chế độ **Tiết kiệm RAM** (trần 24 MB, cửa sổ đệm `15s–30s`, đệm khởi phát `2.5s`, đệm lại `5s`) cho TV Box / máy chiếu cấu hình thấp, kết hợp **ABR ổn định** (`15s` trước khi tăng chất lượng, `bandwidthFraction = 0.65`) và **cô lập luồng tải ảnh poster** (`OkHttpProvider.createImageClient`, tối đa 8 request) để ảnh bìa không tranh băng thông với video.
  - Tự động giới hạn độ phân giải theo màn hình gốc trên thiết bị RAM thấp (ví dụ máy chiếu 720p không tải thừa luồng 1080p/4K), bổ sung mức **Mạng yếu (Tối đa 480p)** trong Cài đặt, chặn domain quảng cáo/tracker bên thứ ba (`doubleclick.net`, `googlesyndication.com`, `histats.com`, v.v.) trên cả WebView & GeckoView (`ContentBlocking.EtpLevel.DEFAULT`), và tắt hiệu ứng GPU thừa trên GeckoView (`glMsaaLevel(0)`, tắt Fission/WebFonts).
  - Đo tốc độ mạng thực tế theo giây qua `TrafficStats` (`KB/s` / `MB/s`) + thời lượng đệm trước (`Đệm Xs`) hiển thị ngay trên trình phát, đánh giá mức mạng (`Tốt` / `Trung bình` / `Mạng chậm`) và **tự động hạ chất lượng** khi nguồn nhúng bị đứng hình kéo dài (`>= 8s`), kèm nút chọn chất lượng thủ công ngay trong menu trình phát.
  - Thử lại với backoff tăng dần (`1.5s → 3s → 6s`), tự phát tiếp tại vị trí đã lưu khi `NetworkMonitor` báo có mạng lại (cho cả luồng `DirectStream` lẫn `EmbedOnly`), và chỉ chuyển server dự phòng khi cùng tập (`slug`) và cùng phiên bản âm thanh (`AudioVersion`).
- **Điều khiển & tối ưu riêng cho Android TV Box**:
  - Hỗ trợ `LAUNCHER`, `LEANBACK_LAUNCHER`, banner `tv_banner.png`, tự nhận diện AOSP TV Box không có `FEATURE_TOUCHSCREEN`, giữ vùng an toàn overscan TV (`36–44dp`) và chống tắt màn hình khi phát (`FLAG_KEEP_SCREEN_ON` + `WebView.keepScreenOn`).
  - **Bỏ qua giới thiệu (Intro) & Quảng cáo bằng remote**: Hiển thị nút **Bỏ qua giới thiệu [OK]** nổi trực quan (thay cho nút web không thể focus trên TV Box), nhấn **OK/Enter** ngay khi nút xuất hiện để nhảy qua intro (mặc định `1:05`, tùy chỉnh `Tắt / 0:30 / 1:05 / 1:30 / 2:00`), hoặc bật **Tự động bỏ qua giới thiệu** trong Cài đặt; tự động nhận diện nút bỏ qua quảng cáo JWPlayer (`.jw-skip`).
  - **Tua & Tốc độ phát linh hoạt (kiểu YouTube)**:
    - Menu **Tốc độ** trên trình phát (hỗ trợ `0.5x`, `1x`, `1.25x`, `1.5x`, `1.75x`, `2x`) áp dụng đồng nhất cho cả Media3 ExoPlayer và trình phát nhúng WebView.
    - Cảm ứng thông minh: chạm 1 lần ẩn/hiện menu, chạm 2 lần nhanh bên trái/phải tua `±10s`, **chạm 2 lần rồi giữ đè** để tua nhanh **`2x`** và buông tay ra tự động trở lại tốc độ trước đó.
    - Remote TV: `D-pad Trái/Phải` tua ±10s kèm HUD cộng dồn không che màn hình, `Fast Forward/Rewind` tua ±30s, `CH+/−` hoặc `Next/Previous` đổi tập nhanh, thanh tiến trình `TvSeekBar` hỗ trợ D-pad, xác nhận Back 2 lần để tránh thoát nhầm ứng dụng.
- **Tìm kiếm & Bộ lọc nhiều tiêu chí cùng lúc**:
  - Màn hình Khám phá (`MobileBrowseScreen` & `TvBrowseScreen`) kết hợp đồng thời **Từ khóa + Phim lẻ / Phim bộ + Thể loại + Quốc gia + Năm phát hành** qua `CatalogQueryPlanner` gắn truy vấn trực tiếp về API VSMOV (không xóa tiêu chí đã chọn trước đó), kèm thanh tóm tắt tiêu chí đang lọc & đánh dấu `✓` trong bảng chọn.
- **Lưu tiến độ & Yêu thích**:
  - Lưu tự động mỗi 10 giây, khi tạm dừng, khi thoát trình phát và khi ứng dụng xuống nền (`ON_PAUSE` / `ON_STOP`) vào Room database, không yêu cầu tài khoản.
- **Chuẩn hóa phụ đề & Tùy chỉnh hiển thị phụ đề toàn diện**:
  - `SubtitleNormalizingDataSource` & `SubtitleContentNormalizer` chuẩn hóa tự động luồng phụ đề `.vtt`/`.srt` ngay khi tải (khắc phục các file `.vtt` có timestamp dấu phẩy `,` kiểu SRT từ VSMOV, thiếu header `WEBVTT`, UTF-8/UTF-16 BOM, tag override kiểu ASS `{\an8}`), ưu tiên tự chọn ngôn ngữ Tiếng Việt (`vi`, `vie`, `en` + track `und`) và lọc track CEA rỗng khi đã có phụ đề rời thực tế.
  - Hỗ trợ tùy chỉnh trực tiếp **5 thuộc tính phụ đề**: **Cỡ chữ** (Nhỏ / Vừa / Lớn / Rất lớn), **Màu chữ** (Trắng / Vàng / Xanh ngọc / Xanh lá), **Nền phụ đề** (Không nền / Mờ nhẹ / Tối 75% / Đen đặc), **Viền & Đổ bóng** (Đổ bóng / Viền đen / Không viền), **Vị trí dọc** (Thấp / Vừa / Cao / Rất cao) — kèm **khung xem trước trực tiếp** và áp dụng tức thì lên Media3 `SubtitleView` từ menu **Phụ đề → Tùy chỉnh kiểu phụ đề** trong Trình phát cũng như trong **Cài đặt** (Mobile & Android TV).

---

## 3. Bảng tương thích thiết bị

- **Phiên bản Android tối thiểu**: **Android 6.0 (API 23)** — `minSdk = 23`, `targetSdk = 35`, `compileSdk = 35`.

| Nhóm thiết bị | Phiên bản OS | Giao diện mặc định | Ghi chú kiểm thử |
|---|---|---|---|
| Điện thoại / Máy tính bảng Android | Android 6.0 – 15 | Mobile Material 3 | Hỗ trợ cảm ứng, xoay ngang khi phát, PiP từ Android 8.0 (API 26+) |
| Android TV / Google TV Box chính hãng | Android TV 8.0 – 14 | Android TV 10-foot | Tự nhận diện qua `UI_MODE_TYPE_TELEVISION` / `FEATURE_LEANBACK` |
| TV Box chạy Android AOSP (không Leanback) | Android 7.1 – 13 | Android TV 10-foot (khi không có cảm ứng) | Tự nhận diện khi thiếu `FEATURE_TOUCHSCREEN`, hoặc bật thủ công ở **Cài đặt → Giao diện TV** |

> **Lưu ý về danh sách mẫu box đã kiểm thử**: Trong phiên bàn giao hiện tại trên máy phát triển Windows, nhóm phát triển chưa kết nối thiết bị Android TV Box vật lý hay màn hình HDMI 4K qua ADB, do đó **chưa ghi nhận mẫu box vật lý nào đã chạy kiểm thử trực tiếp** (chi tiết ở Mục 5).

---

## 4. Lệnh build & Hướng dẫn cài đặt

### Lệnh build & kiểm thử (Windows PowerShell / CMD)
```powershell
# Chạy unit test
.\gradlew.bat testDebugUnitTest

# Build APK phát hành (Release đã ký số & tối ưu R8)
.\gradlew.bat assembleRelease
# Kết quả: app\build\outputs\apk\release\app-release.apk (đã đóng gói tại release\BusMovie-v1.0.0-release.apk)

# Build AAB phát hành (Release)
.\gradlew.bat bundleRelease
# Kết quả: app\build\outputs\bundle\release\app-release.aab (đã đóng gói tại release\BusMovie-v1.0.0-release.aab)
```

### Hướng dẫn tạo AAB phát hành có ký số (Release Signing)
1. Tạo keystore phát hành (chỉ làm 1 lần):
   ```powershell
   keytool -genkey -v -keystore busmovie-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias busmovie
   ```
2. Thêm `signingConfigs.release` vào `app/build.gradle.kts` (đọc mật khẩu từ `keystore.properties` không commit lên Git) và gắn vào `buildTypes.release`.
3. Chạy `.\gradlew.bat bundleRelease` để xuất `app-release.aab` đưa lên Google Play Console.

### Cài APK lên điện thoại Android
1. Gửi hoặc chép file `release\BusMovie-v1.0.0-release.apk` vào điện thoại, hoặc cài qua ADB:
   ```powershell
   adb install -r release\BusMovie-v1.0.0-release.apk
   ```
2. Nếu cài trực tiếp file `.apk` trên điện thoại: bật **Cài đặt ứng dụng không xác định** cho Trình quản lý tệp và mở file APK.

### Cài APK lên Android TV Box
1. Bật **Tùy chọn nhà phát triển → Gỡ lỗi USB / Gỡ lỗi qua mạng (ADB debugging)** trên TV Box.
2. Kết nối ADB qua IP của TV Box (hoặc cài qua USB flash drive bằng trình quản lý tệp như X-plore / Send Files to TV):
   ```powershell
   adb connect <IP_TV_BOX>:5555
   adb install -r release\BusMovie-v1.0.0-release.apk
   ```
3. Nếu TV Box chạy Android AOSP và mở ra giao diện điện thoại: vào tab **Cài đặt → Giao diện TV (cho TV Box)** để bật chế độ TV 10-foot.

### Phát hành bản cập nhật mới qua In-App Updater (không cần gửi APK thủ công)
Ứng dụng tự kiểm tra bản mới ở nền sau khi mở (`UPDATE_MANIFEST_URL` ưu tiên `release/update.json` trên GitHub Raw, fallback sang GitHub Releases API `/releases/latest`) và hiển thị hộp thoại tải + kiểm tra `SHA-256` + mở bộ cài đè ngay trong app (giữ nguyên toàn bộ lịch sử xem, yêu thích, cài đặt phụ đề và nguồn phim).

Khi ra phiên bản mới (ví dụ `v1.1.0`, `versionCode = 2`), chỉ cần 3 bước:
1. Tăng `versionCode` và `versionName` trong `app/build.gradle.kts`, chạy `.\gradlew.bat assembleRelease` (phải ký bằng **cùng một keystore** để cài đè giữ dữ liệu).
2. Đăng file APK mới lên **GitHub Releases** của `Pink1298/bus-movie` (tag `v1.1.0`, đính kèm file `.apk`).
3. Cập nhật file `release/update.json` (`versionCode`, `versionName`, `apkUrl`, `sha256`, `fileSizeBytes`, `releaseNotes`, `mandatory`) và push lên nhánh `main` — mọi máy người dùng sẽ tự nhận thông báo cập nhật ở lần mở app kế tiếp hoặc khi bấm **Cài đặt → Cập nhật ứng dụng → Kiểm tra**.

---

## 5. Báo cáo kiểm chứng hiện trạng

### Đã kiểm chứng trên môi trường phát triển
- **API VSMOV & KKPhim thực tế**: Đã gọi kiểm tra trực tiếp HTTP 200 JSON cho các endpoint VSMOV (`danh-sach/*`, `tim-kiem`, `the-loai`, `quoc-gia`, `nam`, `phim/*`) và KKPhim (`https://phimapi.com/`: `danh-sach/phim-moi-cap-nhat`, `v1/api/danh-sach/{phim-le|phim-bo|hoat-hinh}`, `v1/api/tim-kiem`, `v1/api/the-loai/*`, `v1/api/quoc-gia/*`, `v1/api/nam/*`, `the-loai`, `quoc-gia`, `phim/*`).
- **Unit Test**: **62/62 pass** (`CatalogMultiFilterTest`: 7, `VsmovMapperTest`: 7, `SubtitleNormalizerAndStyleTest`: 7, `KkphimAndFailoverTest`: 6, `AppUpdatePolicyTest`: 5, `TrackSelectionAnd4kPolicyTest`: 5, `NetworkAndAntiLagPolicyTest`: 5, `PlaybackSpeedPolicyTest`: 4, `VsmovEmbedAndPngTsTest`: 4, `IntroSkipAndTvPolicyTest`: 4, `BufferAndFormatTest`: 3, `EmbedUrlPolicyTest`: 2, `PlaybackRetryAndFailoverTest`: 2, `UrlSanitizerTest`: 1) bằng `.\gradlew.bat testDebugUnitTest`.
- **Android Lint & Đóng gói phát hành**: `.\gradlew.bat lintRelease assembleRelease bundleRelease` thành công (0 lỗi Lint, `47` cảnh báo, R8 + shrinkResources, thuần Media3 ExoPlayer không nhúng GeckoView):
  - `release\BusMovie-v1.0.0-release.apk` (3,352,918 bytes, SHA-256: `6B62C958207AC061EC131C65B1EF5C7DB23C75C32303719EC5CF4FABD70BF9F1`, đã xác minh `apksigner verify` exit code 0).
  - `release\BusMovie-v1.0.0-release.aab` (7,078,001 bytes, SHA-256: `CC0C9B903607795A0F223678A59FEB973C977D7EA81D7350D9963D8CC26A4E5F`).
  - `release\update.json`: manifest cập nhật khớp đúng `versionCode = 1`, `versionName = "1.0.0"`, `fileSizeBytes = 3352918` và `sha256` của bản APK phát hành.
- **Kiểm thử chạy thực tế trên Android Emulator (`Medium_Phone_API_36.1`)**:
  - **In-App Updater**: Tự động kiểm tra ở nền sau khi mở app, mục **Cài đặt → Cập nhật ứng dụng** hiển thị đúng `Phiên bản hiện tại: v1.0.0 (Build 1)`, trạng thái xanh `Bạn đang dùng phiên bản mới nhất (v1.0.0).`, nút `Kiểm tra` sẵn sàng và không có lỗi/crash trong logcat.
  - **Nguồn dự phòng KKPhim**: Chuyển sang chế độ `Chỉ KKPhim` trong Cài đặt → Trang chủ hiển thị huy hiệu `KKPhim`, tải đúng banner ngang & poster dọc `500×750` từ `phimimg.com` (*"Cửa Sổ Phòng Ngủ"*, *"Một Chín Tám Tư"*, *"Cuộc Phiêu Lưu Tuyệt Vời Của Bill & Ted"*), màn hình Khám phá & Chi tiết phim (`Vietsub`, tập `Full`) hoạt động đầy đủ. *(Lưu ý: một số CDN video `m3u8` của KKPhim yêu cầu IP Việt Nam — kiểm thử từ IP nước ngoài nhận thông báo giới hạn vùng của CDN).*
  - Phát phim *"Mouse"* (`mouse` từ `v14.streamvsmov.com` — tệp `.vtt` có timestamp dấu phẩy `,`): đối chiếu trực quan tại cùng câu thoại `-Sao mấy con chó cứ sủa thế nhỉ?` (`02:49–02:50`, `1076p`) giữa mức vị trí dọc **Thấp** (3%, sát đáy) và **Rất cao** (24%, nằm hẳn phía trên thanh trượt seekbar, giữ nguyên cỡ chữ `Lớn` màu `Vàng`).
  - Phát phim *"Chốt Chặn Cuối Cùng"* (`chot-chan-cuoi-cung`, từ `v11.streamvsmov.com`, vốn có file `.vtt` chứa timestamp dấu phẩy `00:01:04,779 --> 00:01:07,490`): `VsmovEmbedResolver` tách HLS (`1920×804`) + 2 track phụ đề (`✓ Tiếng Việt (VI)`, `English (EN)`), tự động chọn `Tiếng Việt (VI)` và hiển thị phụ đề tiếng Việt chuẩn xác, không có lỗi `WebvttParser` trong logcat.
  - Đã kiểm thử trước đó với `com.google.android.webview` bị vô hiệu hóa (`pm disable-user --user 0 com.google.android.webview` → `disabled-user`) khi phát *"Hỏa Trường Truy Hung"*: `WebViews: 0` (Total PSS `89,638 KB`), xác nhận phát mượt không cần Android WebView hay GeckoView.

### Các hạng mục cần chạy thêm trên thiết bị TV Box / màn hình 4K thật
- Kiểm thử thao tác 100% bằng remote D-pad trên TV Box vật lý (`rk3326` Android 10) cho luồng tìm phim → chọn tập → phát → tua → đổi chất lượng → thoát → mở lại tiếp tục xem.
- Kiểm thử Picture-in-Picture thực tế trên điện thoại và **chạy thử liên tục ≥ 30 phút với luồng 4K hợp lệ** để ghi nhận số đo dài hạn trên thiết bị đích.
