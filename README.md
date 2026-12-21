# mini相片瀏覽器

`mini相片瀏覽器` 是一款以 Kotlin 與 Jetpack Compose 開發的 Android 相片瀏覽及編輯應用程式。它能讀取裝置授權的圖片與影片、依相片或資料夾瀏覽、查看媒體資訊，並提供畫筆、螢光筆、橡皮擦、模糊、裁切、旋轉、水平翻轉、分享與另存新檔等功能。

## 主要功能

- 依時間瀏覽裝置相片與影片，或依資料夾分類檢視，並可切換「全部／相片／影片」篩選。
- 影片顯示縮圖與片長，可於檢視器內播放、查看影片資訊，播放失敗時可重試或改用外部播放器開啟。
- 單擊切換瀏覽控制列，雙擊放大或還原，雙指縮放與拖曳。
- 照片瀏覽最大放大 30 倍，縮放時以雙指中心為定位點。
- 照片瀏覽控制列隱藏時，同步進入沉浸式全螢幕瀏覽。
- 支援 Android 圖片 `VIEW`、`EDIT` 與單張圖片分享 Intent，可由其他 App 的開啟、編輯或分享選單啟動。
- 畫筆、螢光筆、橡皮擦與模糊工具使用一致的固定螢幕粗細。
- 記住各工具粗細，以及畫筆與螢光筆最後使用的顏色。
- 支援復原、重做、裁切、旋轉、水平翻轉、分享及另存 JPEG。
- 支援淺色、深色及跟隨系統外觀。
- 主畫面 2x2 相片小工具，可調整大小並選擇拼貼版型；每個相框可各自指定照片，控制圖示閒置時自動隱藏。小工具以照片 ID 記住選擇，拍攝新照片不會換掉已選相片。
- 圖庫以分頁方式載入，並監聽 MediaStore 變更自動刷新。
- 依拍攝日期排序，沒有拍攝日期時改用加入媒體庫日期。
- 圖片只在裝置本機處理，不會上傳到遠端服務。

## 系統需求

- Android 8.0（API 26）以上。
- 建置環境：JDK 17、Android SDK 35。
- 建議使用可支援 Android Gradle Plugin 8.8.2 的 Android Studio。

## 快速開始

```powershell
.\gradlew.bat assembleDebug
```

Debug APK 會產生於：

```text
app/build/outputs/apk/debug/app-debug.apk
```

測試發行版本：

```powershell
.\gradlew.bat assemblePrerelease
```

Prerelease APK 會產生於：

```text
app/build/outputs/apk/prerelease/app-prerelease.apk
```

> `prerelease` 會啟用 R8 壓縮，但使用 Android Debug 金鑰簽署，只適合測試，不可作為正式上架版本。

執行測試與品質檢查：

```powershell
.\gradlew.bat testDebugUnitTest lintDebug
```

## 文件

- [使用指南](docs/USER_GUIDE.md)
- [系統架構與技術文件](docs/ARCHITECTURE.md)
- [系統設計文件](docs/SYSTEM_DESIGN.md)
- [建置與發行指南](docs/BUILD_AND_RELEASE.md)
- [變更紀錄](CHANGELOG.md)
- [發行說明](RELEASE_NOTES.md)

## 專案結構

```text
app/src/main/java/com/miniphoto/viewer/
|-- MainActivity.kt
|-- MainViewModel.kt
|-- data/
|   |-- Photo.kt
|   `-- PhotoRepository.kt
|-- util/
|   `-- MediaPermissions.kt
|-- widget/
|   |-- CollageLayout.kt
|   |-- CollageRenderer.kt
|   |-- PhotoWidgetLogic.kt
|   |-- PhotoWidgetProvider.kt
|   |-- PhotoWidgetStateStore.kt
|   |-- PhotoWidgetUpdater.kt
|   |-- WidgetPhotoPickerActivity.kt
|   |-- WidgetPhotoPickerScreen.kt
|   `-- WidgetPhotoPickerViewModel.kt
`-- ui/
    |-- GalleryApp.kt
    |-- PhotoEditorScreen.kt
    |-- VideoMedia.kt
    |-- ZoomablePhoto.kt
    `-- theme/Theme.kt
```

## 桌面相片小工具

在主畫面新增「相片小工具」後，預設以單張顯示最近相片。長按小工具拖曳邊框可調整大小來放大相片；拼貼會依小工具目前比例自動填滿整個版面。底部控制圖示平時隱藏，點擊小工具底部區域才會顯示；顯示後可開啟「編輯拼貼」，4 秒未操作會自動隱藏。

編輯頁提供 7 種預設拼貼版型（單張、左右兩格、上下兩格、一大兩小、一大三小、四宮格、九宮格）。先選擇版型，再點選要設定的相框，從下方縮圖清單挑選照片；上方會即時預覽拼貼結果，按「完成」一次套用並回到桌面。可一次瀏覽最近 500 張照片。

小工具以照片 ID 記住每個相框的選擇，之後拍攝新照片不會換掉已選相片；未指派的相框會自動帶入最近照片，若照片少於相框數則該框留空。點擊相片可開啟 App；若尚未授權，點擊小工具會開啟 App 以完成授權。

## 隱私與權限

應用程式只讀取使用者授權的圖片與影片。Android 13 以上使用 `READ_MEDIA_IMAGES` 與 `READ_MEDIA_VIDEO`，Android 14 另支援使用者選取的媒體存取權；較舊版本使用對應的外部儲存權限。Android 8、9 只在儲存或刪除時要求寫入權限。分享暫存檔透過 `FileProvider` 提供，編輯輸出儲存在 `Pictures/MiniPhotoViewer`；含透明度的圖片輸出為 PNG，其餘輸出為 JPEG。

## 授權

本專案採用 [MIT License](LICENSE)。

Copyright (c) 2026 mark216tw
