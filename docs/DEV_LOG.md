# 開發紀錄

最新紀錄放最上面。每次開發工作都要更新，不要事後補寫。

---

## 2026-12-26 - v1.5.12（versionCode 29）

### 目標
從清單進入瀏覽照片或影片時先保持非全螢幕，點擊畫面才切換全螢幕，再點擊一次取消全螢幕。

### 變更
- `MainActivity.kt`：
  - 新增 `photoViewerControlsVisible` 狀態並接上 `GalleryApp` 的 `setPhotoViewerControlsVisible`（原本為空實作 `{}`）。
  - 系統列改依 `photoViewerFullscreen = photoViewerVisible && !photoViewerControlsVisible` 控制顯示／隱藏：進入檢視頁時維持顯示系統列與上下工具列，點擊切換隱藏時才進入全螢幕，再點擊時恢復顯示並取消全螢幕。
  - 離開檢視頁時仍維持 `requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED`。
- `app/build.gradle.kts`：版本更新為 `versionCode 29`、`versionName 1.5.12`。

### 問題與解法
- 原本 `MainActivity` 只要 `photoViewerVisible` 為 `true` 就直接呼叫 `controller.hide(WindowInsetsCompat.Type.systemBars())`，且 `setPhotoViewerControlsVisible` 為 no-op；改為連動檢視器 `controlsVisible` 狀態即可同步切換工具列與系統列。

### 待辦／已知限制
- 尚未在實機驗證照片與影片進出全螢幕時的系統列過場與點擊反應。

## 2026-12-24 - v1.5.11（versionCode 28）

### 目標
播放影片時顯示上方資訊列、移除下方播放控制列的轉向按鈕，並修正從靜止開始播放時的閃爍問題。

### 變更
- `ui/GalleryApp.kt`：
  - `PhotoViewer` 拆分 `showTopViewerBar = controlsVisible` 與 `showBottomViewerBar = controlsVisible && !isCurrentVideoPlaying`；播放影片時上方 `TopAppBar` 隨控制列顯示／自動隱藏，僅隱藏下方分享／外部開啟／編輯／刪除操作列。
  - 移除傳入 `VideoPlayerPage` 的 `onToggleOrientation`。
- `ui/VideoMedia.kt`：
  - 移除 `VideoPlaybackControlBar` 與 `VideoPlayerPage` 的轉向按鈕及 `onToggleOrientation` 回呼（統一使用上方資訊列的轉向按鈕）。
  - `VideoThumbnail` 的 `produceState` 改以 `videoThumbnailCache` 同步作為初始值，避免重組時閃現佔位圖。
  - 將 `VideoThumbnail` 固定於同一組合樹位置，並新增 `isFirstFrameRendered` 狀態監聽 `MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START`（附 500ms 逾時保險），於首格實際繪製完成後才移除縮圖遮罩。
- `app/build.gradle.kts`：版本更新為 `versionCode 28`、`versionName 1.5.11`。

### 問題與解法
- 從 `IDLE` 進入 `PREPARING` → `PLAYING` 原本會重建兩個不同分支的 `VideoThumbnail`，且在 `onPrepared` 立刻移除縮圖（此時 `SurfaceView` 尚未繪出首格），造成佔位圖與黑畫面閃爍；改為同步讀取快取、共用同一縮圖節點並等待首格繪製完成即可消除。

### 待辦／已知限制
- 尚未在實機確認不同裝置解碼器的首格繪製時機與上方資訊列顯示效果。

## 2026-12-21 - v1.5.10（versionCode 27）

### 目標
播放中的影片於控制列保留轉向按鈕、修正橫向螢幕控制列偏右問題，並加大置中播放控制按鈕間距。

### 變更
- `ui/VideoMedia.kt`：
  - `VideoPlayerPage` 新增 `onToggleOrientation` 回呼，並在 `VideoPlaybackControlBar` 加入 `ScreenRotation` 轉向按鈕（點擊時同步重設控制列自動隱藏計時）。
  - 底部控制列水平安全區改為取左右 `WindowInsets.safeDrawing` 的最大值對稱套用，並將 `navigationBarsPadding()` 改為僅套用底部 inset，確保橫向螢幕有瀏海或導覽列時控制列仍置中。
  - 置中倒退／播放或暫停／快進三個按鈕間距由 `24.dp` 調整為 `40.dp`。
- `ui/GalleryApp.kt`：將 `toggleViewerOrientation` 傳入 `VideoPlayerPage`。
- `app/build.gradle.kts`：版本更新為 `versionCode 27`、`versionName 1.5.10`。

### 問題與解法
- 橫向螢幕時若瀏海位於左側，`WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)` 與 `navigationBarsPadding()` 會產生不對稱的左右留白，使控制列視覺偏右；改為對稱水平 inset（`maxOf(left, right)`）與僅底部導覽列留白即可置中且不遮擋瀏海。

### 待辦／已知限制
- 尚未在實機橫向螢幕確認控制列寬度與各圖示間距。

## 2026-12-21 - v1.5.9（versionCode 26）

### 目標
影片播放中隱藏檢視器頂部工具列與底部操作列，僅保留影片自身的播放控制列。

### 變更
- `ui/VideoMedia.kt`：
  - 新增 `onPlayingChange: (Boolean) -> Unit` 回呼，於目前頁面處於 `PREPARING` 或 `PLAYING` 狀態時回報播放中。
  - 播放中／準備中底部播放控制列改用 `navigationBarsPadding()` 貼齊底部安全區，不再保留隱藏後底部操作列的空白高度。
- `ui/GalleryApp.kt`：
  - `PhotoViewer` 記錄 `playingVideoId` 並計算 `showViewerBars = controlsVisible && !(currentPhoto.isVideo && playingVideoId == currentPhoto.id)`。
  - 頂部 `TopAppBar`、底部操作列與系統列控制狀態改依 `showViewerBars` 顯示／隱藏；暫停、播放結束或切換至相片時自動恢復顯示。
- `app/build.gradle.kts`：版本更新為 `versionCode 26`、`versionName 1.5.9`。

### 問題與解法
- 若只用單一 `Boolean` 記錄播放狀態，切換頁面時前頁的 `onPlayingChange(false)` 可能覆蓋新頁狀態；改以 `playingVideoId` 僅清除自身 ID 避免競態。

### 待辦／已知限制
- 尚未在實機驗證播放中切換控制列與暫停恢復上下列的過場手感。

## 2026-12-21 - v1.5.8（versionCode 25）

### 目標
修正影片播放中隱藏控制列後，再次點擊畫面無法重新顯示控制列的問題。

### 變更
- `ui/VideoMedia.kt`：以 `rememberUpdatedState` 讀取最新的 `controlsVisible`、`playbackState`、`onControlsVisibilityChange` 與 `seekBy`，避免 `pointerInput(video.id)` 閉包捕獲舊的狀態值。
- `app/build.gradle.kts`：版本更新為 `versionCode 25`、`versionName 1.5.8`。

### 問題與解法
- `pointerInput(video.id)` 只以 `video.id` 為 key，單點隱藏控制列後再次點擊時，閉包內的 `controlsVisible` 仍為初始的 `true`，導致 `!controlsVisible` 永遠算出 `false`。改用 `rememberUpdatedState` 後即可即時讀取最新狀態，且不會中斷雙擊偵測。

### 待辦／已知限制
- 無。

## 2026-12-21 - v1.5.7（versionCode 24）

### 目標
優化影片播放前、播放中、暫停中、播放後的操作介面，並提高照片與影片檢視頁上下兩列透明度。

### 變更
- `ui/VideoMedia.kt`：
  - 改以 `PlaybackState`（`IDLE` / `PREPARING` / `PLAYING` / `PAUSED` / `COMPLETED` / `ERROR`）明確管理四種播放狀態與載入／錯誤畫面。
  - 播放前：置中播放鈕加入片長膠囊標籤；進入準備中時保留縮圖與轉圈指示，避免黑屏閃爍。
  - 播放中／暫停中：新增置中圓形控制列（倒退 10 秒／播放或暫停／快進 10 秒），底部控制列加入靜音切換並調降底色不透明度（`0.72f` → `0.45f`）。
  - 播放後：保留最後一格畫面與滿格進度條，並顯示置中與底部「重播」按鈕，可直接從頭重播或拖曳進度條回到任意位置。
  - 播放控制列改用 `AnimatedVisibility` 淡入淡出。
- `ui/GalleryApp.kt`：`PhotoViewer` 上下兩列背景透明度提高（頂部 `0.72f` → `0.32f`、底部 `0.76f` → `0.34f`），並加上 `AnimatedVisibility` 淡入淡出。
- `res/values/strings.xml`：新增 `video_replay_button`、`video_mute_button`、`video_unmute_button`。
- `app/build.gradle.kts`：版本更新為 `versionCode 24`、`versionName 1.5.7`。

### 問題與解法
- 原本播放完成後會重置 `playing = false` 並跳回起始縮圖，沒有明確重播入口；改以 `COMPLETED` 狀態保留 `VideoView` 與最後畫面，重播無需重新準備。

### 待辦／已知限制
- 尚未在實機驗證各裝置解碼器對播放完畢後 `seekTo(0); start()` 的行為。

## 2026-12-21 - v1.5.6（versionCode 23）

### 目標
影片播放時保留單點顯示控制列後 3 秒自動隱藏，並新增雙擊畫面左／右側倒退／快進 10 秒。

### 變更
- `ui/VideoMedia.kt`：
  - 新增 `AUTO_HIDE_CONTROLS_DELAY_MS`（3000ms）自動隱藏計時：僅在播放中且未拖曳進度條時倒數，操作播放／暫停、拖曳進度條或雙擊快進／倒退會重設計時。
  - 播放中改以 `pointerInput` + `detectTapGestures` 處理單點切換控制列、雙擊左半倒退 10 秒／右半快進 10 秒，並顯示 700ms 的 `Replay10` / `Forward10` 圓形提示。
- `ui/GalleryApp.kt`：`VideoPlayerPage` 改接 `onControlsVisibilityChange` 以支援自動隱藏。
- `res/values/strings.xml`：新增 `video_seek_forward_10`、`video_seek_backward_10`。
- `app/build.gradle.kts`：版本更新為 `versionCode 23`、`versionName 1.5.6`。

### 問題與解法
- 無。

### 待辦／已知限制
- 尚未在實機驗證雙擊判定與單點延遲手感。

## 2026-12-21 - v1.5.5（versionCode 22）

### 目標
修正瀏覽影片時，下方影片控制列偏右並超出螢幕右側的問題。

### 變更
- `ui/VideoMedia.kt`：
  - 移除系統 `android.widget.MediaController`（浮動視窗定位在 edge-to-edge、`HorizontalPager` 與顯示瀏海設定下會偏移超出畫面）。
  - 改以內建 Compose `VideoPlaybackControlBar` 顯示播放／暫停按鈕、目前時間、可拖曳進度條（Material 3 `Slider`）與總片長，並避開橫向瀏海／安全區（`WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)`）。
  - 播放中點擊畫面可直接切換控制列顯示狀態，不再被浮動視窗攔截。
- `ui/GalleryApp.kt`：以 `onSizeChanged` 量測檢視器底部操作列高度並傳入 `VideoPlayerPage`，讓影片播放控制列緊貼操作列上方不重疊。
- `res/values/strings.xml`：新增 `video_pause_button` 與 `video_seek_bar`。
- `app/build.gradle.kts`：版本更新為 `versionCode 22`、`versionName 1.5.5`。

### 問題與解法
- `MediaController` 使用獨立的 `WindowManager` 浮動視窗，依 `mAnchor.getLocationOnScreen()` 計算位置與寬度，在 `HorizontalPager` + `enableEdgeToEdge()` + `LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES` 組合下會向右偏移並裁切。改為 Compose 版面內控制列後完全受外層 `Box` 約束，不再偏移或溢出。

### 待辦／已知限制
- 尚未在實機驗證直向／橫向與不同瀏海機型。

## 2026-12-21 - v1.5.4（versionCode 21）

### 目標
改善照片與影片檢視體驗：轉向時保持檢視畫面、全螢幕顯示、系統列與導覽列黑色底色，以及手動轉向功能。

### 變更
- `AndroidManifest.xml`：為 `MainActivity` 加入 `android:configChanges="orientation|screenSize|screenLayout|smallestScreenSize"`，轉向時不重建 Activity，避免影片中斷與跳回清單。
- `MainActivity.kt`：
  - 啟用 `LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES`（API 28+）。
  - 依 `photoViewerVisible` 動態設定 `enableEdgeToEdge`（`SystemBarStyle.dark(Color.BLACK)`），並同步設定 `statusBarColor` / `navigationBarColor` 為黑色與停用導覽列對比遮罩。
  - 進入檢視頁即隱藏系統列與導覽列（全螢幕，`BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`）；離開檢視頁恢復顯示並重設 `requestedOrientation` 為 `SCREEN_ORIENTATION_UNSPECIFIED`。
  - 新增 `toggleViewerOrientation()`，在直向／橫向間手動切換（`SENSOR_LANDSCAPE` / `SENSOR_PORTRAIT`）。
- `ui/GalleryApp.kt`：
  - 以 `rememberSaveable` 保存畫面狀態（`gallerySection`、`selectedBucketId`、`mediaFilter`、檢視器目前項目 ID、`controlsVisible`、`showInfo`），即使系統重建 Activity 仍可停留在正在瀏覽的項目。
  - `PhotoViewer` 改為 `Box` 全螢幕覆蓋控制列，`HorizontalPager` 不再套用 `Scaffold` 內距，切換控制列時畫面不再跳動。
  - 檢視器頂部工具列新增「旋轉螢幕」按鈕（`Icons.Rounded.ScreenRotation`）。
- `res/values/strings.xml`：新增 `viewer_rotate_screen`。
- `app/build.gradle.kts`：版本更新為 `versionCode 21`、`versionName 1.5.4`。

### 問題與解法
- 原本 `GalleryApp` 的 `screen` 狀態僅使用 `remember`，且 `MainActivity` 未處理 `configChanges`，旋轉裝置後 Activity 重建導致畫面跳回清單。
- 原本僅在隱藏控制列時才隱藏系統列，且未將系統列與導覽列背景設為黑色；現於進入檢視頁立即進入全螢幕並設定黑色系統列樣式。

### 待辦／已知限制
- 尚未在實機驗證各廠牌導覽列行為與橫向瀏海區顯示。

## 2026-12-21 - v1.5.3（versionCode 20）

### 目標
將影片檢視頁的背景調整為與照片檢視頁相同的黑色背景。

### 變更
- `ui/VideoMedia.kt`：
  - 為 `VideoThumbnail` 新增 `backgroundColor`（預設 `MaterialTheme.colorScheme.surfaceVariant`）與 `placeholderTint`（預設 `MaterialTheme.colorScheme.onSurfaceVariant`）參數，保留網格與資料夾縮圖原有樣式。
  - 在 `VideoPlayerPage` 呼叫 `VideoThumbnail` 時傳入 `backgroundColor = Color.Black` 與 `placeholderTint = Color.White`，與照片檢視器背景一致。
- `app/build.gradle.kts`：版本更新為 `versionCode 20`、`versionName 1.5.3`。

### 問題與解法
- `VideoThumbnail` 原本固定使用 `MaterialTheme.colorScheme.surfaceVariant`（淺色主題下為偏白的 `0xFFF1E8DF`），在全螢幕影片檢視頁以 `ContentScale.Fit` 顯示時，周圍留白會呈現白色，與照片檢視頁的黑色背景不一致。

### 待辦／已知限制
- 無。

## 2026-12-21 - v1.5.2（versionCode 19）

### 目標
修正影片看得到但無法播放的問題，並提供錯誤提示與外部播放器備援開啟方式。

### 變更
- `ui/VideoMedia.kt`：
  - 修正 `AndroidView` 的 `factory` 與 `update` 連續呼叫兩次 `setVideoURI()` 導致準備流程被重置的問題（於 `factory` 立即設定 `tag = video.uri`）。
  - 以 `FrameLayout` 置中包裹 `VideoView`，修正尺寸與 `SurfaceView` 版面配置，並將 `MediaController` 錨定到容器避免控制列無法顯示。
  - 播放中不再於外層 `Box` 攔截點擊事件，避免吃掉控制列操作。
  - 新增載入指示器、`playbackError` 錯誤畫面、「重試」與 `openVideoExternally()`（「外部播放」）。
- `ui/GalleryApp.kt`：在影片檢視器底部工具列新增「外部播放」按鈕。
- `res/values/strings.xml`：新增影片播放錯誤、重試、外部播放相關文案。
- 版本更新為 `versionCode 19`、`versionName 1.5.2`。

### 問題與解法
- `factory` 未寫入 `view.tag`，第一次組成時 `update` 判定 `tag != video.uri` 又呼叫一次 `setVideoURI()`，打斷播放準備；修正後僅設定一次。
- 先前 `setOnErrorListener` 靜默退回縮圖，若遇到系統 `VideoView` 不支援的編碼，使用者只會看到按鈕沒反應；現改顯示明確錯誤並提供一鍵外部播放器開啟。

### 待辦／已知限制
- 若裝置的內建解碼器不支援特定編碼（如某些 HEVC／MKV 檔），需透過「外部播放」交由支援該格式的播放器開啟。

## 2026-12-21 - v1.5.1（versionCode 18）

### 目標
修正瀏覽資料夾時只看到照片、看不到資料夾內影片的問題。

### 變更
- `util/MediaPermissions.kt`：新增 `hasFullVideoReadPermission()`，區分完整影片權限與部分相片授權。
- `data/PhotoRepository.kt`：新增 `loadFolderMedia(bucketId, includeImages, includeVideos)`，直接依 `BUCKET_ID` 查詢該資料夾內的全部相片與影片。
- `MainViewModel.kt`：新增 `folderMedia` 狀態、`loadFolderMedia()` 與 `hasFullVideoPermission`；開啟資料夾時完整載入該目錄下所有相片與影片，重新整理時一併更新目前開啟的資料夾。
- `MainActivity.kt`：同步追蹤並傳入 `hasFullVideoPermission` 與 `loadFolderMedia`。
- `ui/GalleryApp.kt`：開啟資料夾時改用 `folderMedia` 作為資料來源；未取得完整影片權限時顯示「允許影片存取」提示卡片，可直接請求權限。
- `res/values/strings.xml`：新增 `video_permission_banner`。
- 版本更新為 `versionCode 18`、`versionName 1.5.1`。

### 問題與解法
- 舊版已授予 `READ_MEDIA_IMAGES` 後，升級不會自動重彈 `READ_MEDIA_VIDEO` 授權，且 `GalleryScreen` 只從全域前 120 筆分頁中篩選資料夾內容，導致較舊影片或未授權影片無法顯示。
- 改為：未取得完整影片權限時顯示一鍵授權橫幅；點進資料夾時直接依 `BUCKET_ID` 查詢該資料夾全部圖片與影片。

### 待辦／已知限制
- 若影片存放在 `.nomedia` 目錄或尚未被 MediaStore 索引，仍無法透過 MediaStore 查到。

## 2026-12-21 - v1.5.0（versionCode 17）

### 目標
在「相片」與「資料夾」功能中加入影片檢視與播放支援，讓使用者能瀏覽指定資料夾下的影片。

### 變更
- `AndroidManifest.xml`：新增 `READ_MEDIA_VIDEO` 權限宣告。
- `util/MediaPermissions.kt`：新增 `hasVideoReadPermission()` 與 `mediaReadPermissions()`（保留小工具使用的 `imageReadPermissions()`）。
- `data/Photo.kt`：新增 `isVideo`、`durationMillis` 欄位（預設值維持既有呼叫相容）。
- `data/PhotoRepository.kt`：新增 `loadVideos()`、`videoItemId()`、`mergeMediaByDate()`，並同步監聽 `MediaStore.Video.Media` 變更。
- `MainViewModel.kt`：分頁同時載入相片與影片並依時間合併，分開管理相片／影片權限與 offset。
- `MainActivity.kt`：主畫面權限請求改用 `mediaReadPermissions()`，並依媒體實際 MIME type 決定分享類型（支援 `video/*`）。
- 新增 `ui/VideoMedia.kt`：原生影片縮圖載入（`LruCache` 快取）、片長格式化與內建 `VideoView` + `MediaController` 播放元件。
- `ui/GalleryApp.kt`：新增 `全部／相片／影片` 篩選 `FilterChip`（適用於「相片」與資料夾內）、影片縮圖與片長角標、資料夾相片／影片數量顯示、檢視器內建影片播放與影片資訊面板；影片隱藏「編輯」按鈕。
- `res/values/strings.xml`：新增篩選與影片相關繁體中文文案。
- `PhotoOrderingTest.kt`、`VideoMediaTest.kt`：新增影片 ID 與片長格式化單元測試。
- 版本更新為 `versionCode 17`、`versionName 1.5.0`。

### 問題與解法
- `MediaStore.Images` 與 `MediaStore.Video` 的 `_ID` 可能重複，導致 `LazyVerticalGrid` 與檢視器索引衝突；以 `videoItemId = -rawId - 1L` 轉為負數 ID，維持 URI 不變並避免碰撞。
- 專案未導入 `coil-video`，為避免新增外部依賴，改用 API 29+ `loadThumbnail` 與 API 26–28 `MediaMetadataRetriever` 產生影片縮圖，搭配記憶體 `LruCache`。
- 小工具僅處理靜態圖片，`loadPhotos()` 保持只查詢圖片，避免影響既有拼貼小工具。

### 待辦／已知限制
- 尚未於實機驗證不同影片格式（如 HEVC、MKV）的縮圖與 `VideoView` 播放相容性。
- 影片播放使用系統 `VideoView` 與 `MediaController`，無進階手勢快轉或背景播放。

## 2026-11-29 - v1.4.1（versionCode 16）

### 目標
修正小工具調整成非正方形後，拼貼照片無法填滿版面、上下或左右出現深色邊的問題。

### 變更
- `widget/PhotoWidgetLogic.kt`：新增 `calculateWidgetBitmapSize`，依直向／橫向取用 AppWidget options 的 min/max 寬高換算目標 px。
- `widget/PhotoWidgetProvider.kt`：`renderWidget` 讀取 `getAppWidgetOptions`，以實際比例作為 `CollageRenderer` 的目標寬高，取代固定正方形。
- `res/layout/photo_widget.xml`：`widget_image` 的 `scaleType` 由 `fitCenter` 改為 `fitXY`，確保滿版。
- `PhotoWidgetLogicTest.kt`：新增尺寸換算、零值退回與最小 1px 測試。
- 版本更新為 `versionCode 16`、`versionName 1.4.1`。

### 問題與解法
- 舊版固定以 512×512 正方形合成，搭配 `fitCenter`，非正方形小工具就會留深色邊。
- 改以 AppWidget options 的尺寸產生對應比例 bitmap，再以 `fitXY` 填滿；比例已相符，拉伸幅度極小。
- `ACTION_APPWIDGET_OPTIONS_CHANGED` 原本即會重繪，調整大小後會自動套用新比例。

### 待辦／已知限制
- 舊版 Launcher 可能無法可靠回報尺寸，無效時退回正方形並可能出現輕微拉伸。
- 尚未在不同廠牌 Launcher 實測 4x2、2x4 等極端比例。

## 2026-11-29 - v1.4.0（versionCode 15）

### 目標
調整拼貼版型：移除斜線分割版型，新增「一大三小」與「九宮格」，讓矩形版型排列更直覺。

### 變更
- `widget/CollageLayout.kt`：移除 `DIAGONAL_TWO`、`DIAGONAL_THREE` 與僅供斜線使用的 `polygon(...)`；新增 `ONE_LARGE_THREE_SMALL`（左大滿高、右側三框上下均分）與 `GRID_3X3`（九格等分）。
- 版型順序調整為：單張、左右兩格、上下兩格、一大兩小、一大三小、四宮格、九宮格。
- `res/values/strings.xml`：移除斜線版型文案，新增「一大三小」「九宮格」。
- `README.md`、`docs/USER_GUIDE.md`：更新版型清單描述。
- 版本更新為 `versionCode 15`、`versionName 1.4.0`。

### 問題與解法
- 舊小工具若曾儲存斜線版型 ID，`CollageLayouts.byId` 找不到時會自動退回單張，無需額外遷移。

### 待辦／已知限制
- 未於實機逐一檢視九宮格在極小尺寸下的框線間距。

## 2026-11-29 - v1.3.0（versionCode 14）

### 目標
讓桌面小工具支援可選擇的拼貼版型，並可為每個相框各自選擇不同照片。

### 變更
- 新增 `widget/CollageLayout.kt`：7 種預設版型（單張、左右、上下、一大兩小、四宮格、斜線對切、斜線三格）與正規化多邊形座標。
- 新增 `widget/CollageRenderer.kt`：把多框照片合成一張 Bitmap，支援多邊形裁切、EXIF 轉正、外框圓角與框線間隔。
- `PhotoWidgetProvider.kt`：改用拼貼渲染；移除上一張／下一張與相關廣播，控制列只保留編輯按鈕。
- `PhotoWidgetStateStore.kt`：新增版型與逐框照片 ID 儲存；第 0 框沿用舊版 `photo_id` 遷移。
- `PhotoWidgetLogic.kt`：新增 `resolveFramePhotoIndex`；未指定或照片被刪除時依相框索引退回最近照片。
- `WidgetPhotoPickerViewModel.kt`、`WidgetPhotoPickerScreen.kt`、`WidgetPhotoPickerActivity.kt`：改為版型選擇、相框選擇、即時預覽與「完成」一次套用。
- `photo_widget.xml`、`strings.xml`：控制列改為單一編輯按鈕，新增版型與編輯頁文案。
- 版本更新為 `versionCode 14`、`versionName 1.3.0`。

### 問題與解法
- RemoteViews 不支援自訂 View 與斜線裁切，因此改在 App 端以 Canvas／Path 合成整張拼貼 Bitmap，再交給 ImageView 顯示。
- 新舊資料相容：沒有版型記錄時視為單張；沒有逐框 ID 時第 0 框沿用舊 `photo_id`。
- 為避免超過 `RemoteViews` 的 Binder 傳輸限制，拼貼以正方形合成、邊長 512px、RGB_565，逐框解碼後立即回收。

### 待辦／已知限制
- 小工具內無法直接點選個別相框，需開啟編輯頁。
- 未指定相框會自動帶入最近照片；照片少於相框數時該框留空。
- Launcher 的小工具預覽仍為靜態示意，無法顯示實際拼貼。
- 拼貼以正方形合成；小工具調成非正方形時會置中並留深色邊，避免裁切相框。

## 2026-11-29 - v1.2.1（versionCode 13）

### 目標
移除小工具控制列的「重新整理／更新」按鈕，並修正選照片頁選好照片後沒有自動關閉的問題。

### 變更
- `photo_widget.xml`：移除 `widget_refresh` 按鈕，控制列剩上一張、下一張、選擇相片。
- `strings.xml`：移除 `widget_refresh`，並更新小工具描述。
- 刪除不再使用的 `drawable/ic_widget_refresh.xml`。
- `PhotoWidgetProvider.kt`：移除 `ACTION_REFRESH`，以及只為重新整理而存在的 `resetIndex` 參數與分支。
- `AndroidManifest.xml`：`WidgetPhotoPickerActivity` 改為獨立任務（`taskAffinity`）、`singleTop`，並排除於最近使用清單。
- `PhotoWidgetProvider.kt`：啟動選照片頁的 Intent 加上 `FLAG_ACTIVITY_NEW_TASK`。
- `WidgetPhotoPickerActivity.kt`：新增 `onNewIntent`，重用實例時更新對應小工具並重建畫面。
- 版本更新為 `versionCode 13`、`versionName 1.2.1`。

### 問題與解法
- 選照片頁原本與主 App 同任務且使用預設啟動模式；若先前按 Home 離開，舊選照片頁會留在背景，下次開啟時再疊一層。選完只結束最上層，底下的舊實例又露出來，看起來就像沒有關閉。
- 改為獨立任務加上 `singleTop` 與 `onNewIntent`，選完 `finish()` 後整個任務移除，回到桌面。

### 待辦／已知限制
- 若裝置上仍留有修正前版本造成的多層選照片頁，更新後需先按一次返回清掉舊實例。
- 選照片頁仍以最近 500 張為範圍。

## 2026-11-29 - v1.2.0（versionCode 12）

### 目標
修正拍攝新照片後，小工具已選好的照片會跳到最新一張的問題（改以照片 ID 記錄選擇），並新增可一次瀏覽多張照片的選照片頁面。

### 變更
- `widget/PhotoWidgetStateStore.kt`：新增 `photo_id_*` 狀態，以照片 ID 記錄選擇（`-1` 代表跟隨最新）。
- `widget/PhotoWidgetLogic.kt`：新增 `resolveSelectedPhotoIndex`，依照片 ID 解析索引；照片已刪除時回到最新一張。
- `widget/PhotoWidgetProvider.kt`：
  - 繪製時改用照片 ID 解析，不再只依位置索引。
  - 前後切換改用實際照片清單，移除固定 501 張的假設。
  - 權限不足／讀取失敗／空清單時不再清除已儲存的選擇。
  - 新增「選擇相片」按鈕與啟動選照片頁的 PendingIntent。
- `photo_widget.xml`、`ic_widget_picker.xml`、`strings.xml`：新增選照片按鈕、圖示與文案。
- 新增 `widget/WidgetPhotoPickerActivity.kt`、`WidgetPhotoPickerViewModel.kt`、`WidgetPhotoPickerScreen.kt`：全螢幕選照片頁，瀏覽最近 500 張並點選即套用。
- `util/MediaPermissions.kt`：抽出 `imageReadPermissions()` 供首頁與選照片頁共用。
- `AndroidManifest.xml`：註冊選照片 Activity。
- 版本更新為 `versionCode 12`、`versionName 1.2.0`。

### 問題與解法
- 舊版只儲存位置索引，新照片插入最前面後，同一個索引就對應到別張（更新的）照片，看起來像自己跳到第一張。
- 改為儲存照片 ID，並在每次繪製時重新解析索引，拍新照片不再影響已選照片。
- 舊資料遷移：沒有 ID 時沿用舊索引，索引 0 視為跟隨最新，大於 0 則釘選該張。
- 依需求，已釘選照片被刪除時回到最新一張。

### 待辦／已知限制
- 選照片頁仍以最近 500 張為範圍，超出範圍的舊照片暫不列入。
- 2x2 小工具底部控制列改為 4 個圖示，需在不同 Launcher 實機確認點擊範圍。
- 控制圖示自動隱藏仍依賴 App 程序存活。

## 2026-11-08 - v1.1.7（versionCode 11）

### 目標
讓小工具控制圖示平時自動隱藏，點擊底部控制區域才顯示，並在閒置數秒後再次隱藏。

### 變更
- `PhotoWidgetStateStore.kt`：新增每個小工具的 `controlsVisible` 狀態。
- `PhotoWidgetProvider.kt`：
  - 新增 `ACTION_SHOW_CONTROLS`、`ACTION_HIDE_CONTROLS`。
  - 未操作時圖示以 `INVISIBLE` 隱藏，整條底部區域仍可點擊以顯示圖示。
  - 顯示後 4 秒未操作自動隱藏；切換照片或重新整理會重新計時。
  - 系統更新、小工具尺寸變更或 App 回到前景時回到隱藏狀態。
- `README.md`、`docs/USER_GUIDE.md`：補充控制圖示自動隱藏與點擊顯示的操作說明。
- 版本更新為 `versionCode 11`、`versionName 1.1.7`。

### 問題與解法
- RemoteViews 無法在 Launcher 內直接執行計時動畫，改以 Handler 延遲送出隱藏廣播；程序若被系統回收，圖示可能維持顯示直到下次更新。

### 待辦／已知限制
- 自動隱藏計時依賴 App 程序存活，極端情況下可能延後隱藏。
- 尚未在不同 Launcher 與省電模式下實測點擊區域與自動隱藏時機。

## 2026-11-08 - v1.1.6（versionCode 10）

### 目標
將小工具控制圖示顏色調淺，在沒有底色與漸層的情況下仍保持可見。

### 變更
- `widget_control_tint.xml`：啟用圖示由 `#4D4D4D` 改為 `#8C8C8C`，停用圖示改為 `#808C8C8C`。
- 版本更新為 `versionCode 10`、`versionName 1.1.6`。

### 問題與解法
- 無。

### 待辦／已知限制
- 淺灰圖示在明亮相片上對比仍可能偏低。

## 2026-11-08 - v1.1.5（versionCode 9）

### 目標
移除小工具控制列底部漸層，讓按鈕區域完全透明，只保留深灰圖示。

### 變更
- `photo_widget.xml`：`widget_controls` 背景改為 `@android:color/transparent`。
- 刪除不再使用的 `widget_controls_scrim.xml`。
- 版本更新為 `versionCode 9`、`versionName 1.1.5`。

### 問題與解法
- 無。

### 待辦／已知限制
- 底部已無漸層與底色，深灰圖示在暗色相片上可能較不清楚。

## 2026-11-08 - v1.1.4（versionCode 8）

### 目標
將小工具控制條底色改為全透明，只保留底部漸層與深灰圖示。

### 變更
- `widget_control_bar.xml`：底色由 `#1AFFFFFF` 改為 `#00000000`。
- 版本更新為 `versionCode 8`、`versionName 1.1.4`。

### 問題與解法
- 無。

### 待辦／已知限制
- 尚未在不同桌布亮度下確認深灰圖示是否仍足夠清楚。

## 2026-11-08 - v1.1.3（versionCode 7）

### 目標
將小工具的三個控制按鈕整合為單一底部控制條，並讓底條更淡、更透明，降低視覺存在感。

### 變更
- `photo_widget.xml`：新增 `widget_control_bar` 容器，三個按鈕改為透明背景，共用同一個圓角底條。
- 新增 `widget_control_bar.xml`：`#1AFFFFFF`（約 10% 白）圓角底條。
- 移除原本的 `widget_control_background.xml`。
- 按鈕高度維持 36dp，圖示維持深灰 `#4D4D4D`。
- 版本更新為 `versionCode 7`、`versionName 1.1.3`。

### 問題與解法
- 若三個按鈕各自保有背景，即使降低透明度仍會看起來像三個獨立按鈕；改由外層容器統一繪製底條，按鈕只保留圖示。

### 待辦／已知限制
- 尚未在不同桌布亮度與 Launcher 下實測底條與深灰圖示的辨識度。

## 2026-11-08 - v1.1.2（versionCode 6）

### 目標
讓小工具控制列保持可見但不搶眼：提高按鈕背景透明度、圖示改為深灰色，並略微降低按鈕高度。

### 變更
- `widget_control_background.xml`：半透明底色由 `#40000000` 改為淺色 `#26FFFFFF`（約 15% 白）。
- `widget_control_tint.xml`：啟用圖示改為深灰 `#4D4D4D`，停用圖示改為半透明深灰 `#804D4D4D`。
- `photo_widget.xml`：按鈕高度由 40dp 降為 36dp。
- 底部漸層 `widget_controls_scrim` 維持不變。
- 版本更新為 `versionCode 6`、`versionName 1.1.2`。

### 問題與解法
- 深灰圖示若搭配原本的深色底，在暗部會不易辨識；改為淺色半透明底以維持對比，同時降低視覺存在感。

### 待辦／已知限制
- 尚未在不同 Launcher、桌布顏色與螢幕密度下實測按鈕可辨識度。

## 2026-11-08 - v1.1.1（versionCode 5）

### 目標
改善相片小工具底部控制列的操作手感：按鈕加大、圖示線條加粗，同時保留底部漸層並讓按鈕維持半透明疊在相片上。

### 變更
- `res/layout/photo_widget.xml`：按鈕高度由 32dp 提高至 40dp，縮小按鈕間距與左右留白，圖示留白由 7dp 改為 6dp；訊息文字增加底部留白避免被控制列遮住。
- `ic_widget_previous.xml`、`ic_widget_next.xml`：改為描邊式箭頭，線寬 2.8，圓角端點。
- `ic_widget_refresh.xml`：保留原圖形並加上同色描邊，提高視覺粗細。
- `widget_control_background.xml`：半透明背景由 `#59000000` 調整為 `#40000000`。
- 保留 `widget_controls_scrim` 底部漸層。
- 版本更新為 `versionCode 5`、`versionName 1.1.1`。

### 問題與解法
- 2x2 小工具寬度有限，改以增加高度、減少間距與留白來擴大點擊面積，避免按鈕過窄。

### 待辦／已知限制
- 尚未在不同 Launcher 與螢幕密度下實測按鈕實際點擊尺寸。

## 2026-11-08 - v1.1.0（versionCode 4）

### 目標
新增主畫面 2x2 相片小工具。使用者可自行調整小工具大小來放大相片，以左右按鈕切換照片，並可手動重新整理；重新整理後回到第一張照片。

### 變更
- 新增 `widget/PhotoWidgetProvider.kt`：以 `AppWidgetProvider` 與 `RemoteViews` 顯示相片，提供上一張、下一張、重新整理與點擊開啟 App。
- 新增 `widget/PhotoWidgetStateStore.kt`：依 `appWidgetId` 保存目前相片索引。
- 新增 `widget/PhotoWidgetLogic.kt`：索引邊界處理與圖片取樣計算。
- 新增 `widget/PhotoWidgetUpdater.kt`：App 回到前景或權限變更時觸發小工具更新。
- 新增 `util/MediaPermissions.kt`：集中相片權限判斷，`MainActivity` 改用共用函式。
- 新增 `res/layout/photo_widget.xml`、`res/xml/photo_widget_info.xml`、小工具圖示與背景。
- 新增 `res/values/strings.xml`，小工具文案改由資源檔提供。
- `AndroidManifest.xml`：註冊小工具 receiver 與 provider metadata。
- 新增 `PhotoWidgetLogicTest.kt`：測試索引邊界與圖片取樣。
- 版本更新為 `versionCode 4`、`versionName 1.1.0`。

### 問題與解法
- 桌面小工具無法使用 Compose 的 `HorizontalPager` 或雙指縮放，改以 RemoteViews 按鈕切換相片；縮放需求改由調整小工具尺寸實現。
- `RemoteViews` 傳遞 Bitmap 受 Binder 大小限制，小工具圖片限制長邊 512px 並使用 RGB_565。
- 小工具無法自行跳出權限對話框，未授權時顯示提示，點擊後開啟 App 授權。
- 小工具以 `goAsync` 搭配 Mutex 序列化更新，避免連續點擊造成索引競爭。

### 待辦／已知限制
- 小工具僅載入最近 500 張相片，超過部分需開啟 App 瀏覽。
- 桌面小工具不支援雙指縮放與手勢滑動，這是 Android AppWidget 平台限制。
- 尚未在不同廠牌 Launcher 與 Android 8、12、13、14 實機驗證尺寸與權限流程。

## 2026-10-31 - v1.0.2-prerelease（versionCode 3）

### 目標
修正直向照片放大後的拖曳範圍，將最大縮放提高至 30 倍，並建置 Pre-release APK 發佈。

### 變更
- `ZoomablePhoto.kt`：依 Coil 解碼後尺寸計算拖曳邊界，最大縮放改為 30 倍。
- `PhotoEditorScreen.kt`：編輯器同步使用 30 倍縮放上限。
- `ZoomTransformTest.kt`：新增直向照片邊界測試並更新最大倍率測試。
- `README.md`、`docs/USER_GUIDE.md`、`docs/BUILD_AND_RELEASE.md`：更新縮放倍率與發行指令。
- 新增 `RELEASE_NOTES.md`，並整理 `CHANGELOG.md`。

### 問題與解法
- EXIF 旋轉照片的 MediaStore 尺寸可能與實際顯示方向不同，導致垂直邊界被低估；改用 Coil 解碼後的圖片比例計算邊界。

### 待辦／已知限制
- 尚未在實體裝置驗證不同廠牌相機的 EXIF 方向資料與 30 倍縮放操作手感。

## 2026-10-31 - v1.0.1（versionCode 2）

### 目標
改善直向照片放大後的瀏覽範圍，並將最大縮放倍率提高至 25 倍。

### 變更
- `ZoomablePhoto.kt`：依 Coil 解碼後尺寸計算拖曳邊界，並將最大縮放統一為 25 倍。
- `PhotoEditorScreen.kt`：編輯器同步使用 25 倍縮放上限。
- `ZoomTransformTest.kt`：新增直向照片邊界測試並更新最大倍率測試。

### 問題與解法
- EXIF 旋轉照片的 MediaStore 尺寸可能與實際顯示方向不同，改用 Coil 解碼後的圖片比例計算邊界。

### 待辦／已知限制
- 尚未在實體裝置驗證不同廠牌相機產生的 EXIF 方向資料。
