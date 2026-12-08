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
4. **Phân loại nguồn phát an toàn & Trình phát nhúng nội bộ cho TV Box**:
   - Chỉ đưa URL media trực tiếp đã xác minh (`DirectStream`: ưu tiên **HLS `.m3u8` > DASH `.mpd` > MP4**) vào ExoPlayer.
   - Hiện tại các tập trên API công khai của VSMOV trả về `link_embed` (`https://v*.streamvsmov.com/video/...`) hoặc `null`. Ứng dụng **không** đưa `link_embed` vào ExoPlayer và **không** đẩy ra trình duyệt ngoài (vì TV Box không thuận tiện dùng trình duyệt), mà phát trực tiếp bằng **trình phát WebView toàn màn hình nội bộ (`EmbedWebPlayer`)** có:
     - Tự động phát & đồng bộ vị trí xem qua cầu nối JavaScript (`JWPlayer` / `<video>`).
     - Chặn popup/redirect quảng cáo ngoài domain `vsmov.com` / `streamvsmov.com` (`EmbedUrlPolicy`).
     - Chặn WebView cướp focus D-pad để điều khiển 100% bằng remote TV (Play/Pause, tua ±10s/±30s, bỏ qua giới thiệu / bỏ qua quảng cáo bằng nút OK, chuyển tập qua CH+/−, đổi server, nút Back, giữ sáng màn hình `keepScreenOn`, lưu tiến độ vào Room).

---

## 2. Kiến trúc & tính năng chính

- **Phát 4K & Giảm gián đoạn theo đường truyền**:
  - Mặc định chọn **Tự động (ABR)** dùng `AdaptiveTrackSelection.Factory(8s, 15s, 15s, 0.72f)` kết hợp `DefaultBandwidthMeter` (`resetOnNetworkTypeChange = true`) để hạ bitrate nhanh trước khi hụt buffer và tăng mượt khi mạng ổn định.
  - Tách riêng `OkHttpClient` cho API (có cache đĩa 20 MB) và cho luồng video (`ConnectionPool(10, 5, MINUTES)`, `pingInterval(30s)`, `Dispatcher` riêng) để tải ảnh/API không tranh chấp băng thông với phân đoạn video, kèm `DefaultLoadErrorHandlingPolicy(3)` tự thử lại phân đoạn lỗi tạm thời.
  - Hỗ trợ tùy chọn **Giới hạn chất lượng (Tự động / Tối đa 1080p / Tiết kiệm 720p)** và **Tự động giới hạn 720p trên mạng di động/đo lưu lượng**, tự cập nhật theo thời gian thực khi đổi từ Wi-Fi sang 4G/5G và hiển thị trực tiếp loại mạng (`LAN` / `Wi-Fi` / `Di động`) + độ phân giải đang phát ngay trên trình phát.
  - **Không suy đoán 4K từ tên phim hay nhãn API**: tùy chọn `4K (2160p)` chỉ xuất hiện khi ExoPlayer xác nhận luồng thực sự có track `>= 2160p` **và** `DeviceCapabilityInspector` xác nhận thiết bị có bộ giải mã phần cứng 4K (`HEVC` / `AVC` / `VP9` / `AV1`).
  - Tự động hạ xuống tối đa `1080p` nếu decoder 4K báo lỗi phần cứng và hiển thị chất lượng đang phát.
  - Hồ sơ bộ đệm (`BufferConfigProvider`) có chế độ **Tiết kiệm RAM** (trần 24 MB) cho TV Box cấu hình thấp và giới hạn tải trước tập kế tiếp (`NextEpisodePreloadGuard`) chỉ cho phép khi buffer đang khỏe (`>= 10s`) và không rebuffer.
  - Thử lại với backoff tăng dần (`1.5s → 3s → 6s`), tự phát tiếp tại vị trí đã lưu khi `NetworkMonitor` báo có mạng lại (cho cả luồng `DirectStream` lẫn `EmbedOnly`), và chỉ chuyển server dự phòng khi cùng tập (`slug`) và cùng phiên bản âm thanh (`AudioVersion`).
- **Điều khiển & tối ưu riêng cho Android TV Box**:
  - Hỗ trợ `LAUNCHER`, `LEANBACK_LAUNCHER`, banner `tv_banner.png`, tự nhận diện AOSP TV Box không có `FEATURE_TOUCHSCREEN`, giữ vùng an toàn overscan TV (`36–44dp`) và chống tắt màn hình khi phát (`FLAG_KEEP_SCREEN_ON` + `WebView.keepScreenOn`).
  - **Bỏ qua giới thiệu (Intro) & Quảng cáo bằng remote**: Hiển thị nút **Bỏ qua giới thiệu [OK]** nổi trực quan (thay cho nút web không thể focus trên TV Box), nhấn **OK/Enter** ngay khi nút xuất hiện để nhảy qua intro (mặc định `1:05`, tùy chỉnh `Tắt / 0:30 / 1:05 / 1:30 / 2:00`), hoặc bật **Tự động bỏ qua giới thiệu** trong Cài đặt; tự động nhận diện nút bỏ qua quảng cáo JWPlayer (`.jw-skip`).
  - **Tua & Phím tắt TV Remote**: `D-pad Trái/Phải` tua ±10s kèm HUD cộng dồn không che màn hình, `Fast Forward/Rewind` tua ±30s, `CH+/−` hoặc `Next/Previous` đổi tập nhanh, thanh tiến trình `TvSeekBar` hỗ trợ D-pad, xác nhận Back 2 lần để tránh thoát nhầm ứng dụng.
- **Lưu tiến độ & Yêu thích**:
  - Lưu tự động mỗi 10 giây, khi tạm dừng, khi thoát trình phát và khi ứng dụng xuống nền (`ON_PAUSE` / `ON_STOP`) vào Room database, không yêu cầu tài khoản.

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

---

## 5. Báo cáo kiểm chứng hiện trạng

### Đã kiểm chứng trên môi trường phát triển
- **API VSMOV thực tế**: Đã gọi kiểm tra trực tiếp HTTP 200 JSON cho `danh-sach/phim-moi-cap-nhat`, `danh-sach/phim-le`, `danh-sach/phim-bo`, `tim-kiem`, `the-loai`, `the-loai/hanh-dong`, `quoc-gia`, `quoc-gia/au-my`, `nam`, `nam/2025`, `phim/mau-xanh-cuoi-cung`, `phim/avengers-4-hoi-ket-178544376755563`, `phim/nang-tua-vu-son` và `bao-ve-dat-me`.
- **Unit Test**: **24/24 pass** (`VsmovMapperTest`: 7, `TrackSelectionAnd4kPolicyTest`: 5, `IntroSkipAndTvPolicyTest`: 4, `BufferAndFormatTest`: 3, `EmbedUrlPolicyTest`: 2, `PlaybackRetryAndFailoverTest`: 2, `UrlSanitizerTest`: 1) bằng `.\gradlew.bat testDebugUnitTest`.
- **Android Lint & Đóng gói phát hành**: `.\gradlew.bat lintRelease assembleRelease bundleRelease` thành công (0 lỗi Lint, R8 + shrinkResources):
  - `release\BusMovie-v1.0.0-release.apk` (3,253,913 bytes, SHA-256: `3CA7D8ECC7DE7AAD1B1EB9A79ECDED38563B46F620D7F3871A70FC83C307CC9E`, đã xác minh `apksigner verify` exit code 0).
  - `release\BusMovie-v1.0.0-release.aab` (6,832,948 bytes, SHA-256: `2900A93C95EBF722AB1700F6CACD92AA18979B0FD21880E0F727A1DAA19632F7`).

### Các hạng mục cần chạy trên thiết bị thật (chưa thực hiện do chưa kết nối TV Box / màn hình 4K qua ADB)
- Kiểm thử thao tác 100% bằng remote D-pad trên TV Box thật cho luồng tìm phim → chọn tập → phát → tua → đổi chất lượng → thoát → mở lại tiếp tục xem.
- Kiểm thử Picture-in-Picture và xoay ngang thực tế trên điện thoại.
- **Chạy thử liên tục ≥ 30 phút với luồng 4K hợp lệ trên TV Box + màn hình 4K** để ghi nhận số đo thực tế trên thiết bị đích.
