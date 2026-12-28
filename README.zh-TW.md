# World Clock Flip — 世界時鐘天氣 Widget

> [English version](README.md) | 繁體中文

一個 Android 桌面 widget：上方是本地翻頁鐘＋天氣，下方是世界城市卡片。
出國時自動多一張台灣卡，點卡片就能換任意城市，App 內建線上更新，
不用每次手動下載 APK。

> English summary: a compact wide-flat (about 4×2) Android home-screen widget with a local flip
> clock + weather on top and world-city cards below. 2 cards at home
> (Taiwan), 3 cards abroad with Taiwan first. Tap the flip clock for
> alarms, tap a card to pick any city. Weather refreshes every
> 6 hours. Cards recolour by sky phase × weather × temperature.
> In-app self-update via a public `version.json` + GitHub Releases.
>
> Repo: https://github.com/anson29liu/world-clock-flip

---

## 功能需求（實際規格）

- **尺寸**：預設寬扁緊湊版（約 4×2 格），一個整合式 widget。
  版面以 launcher 給的實際寬高（dp）為準：拉高時卡片高度封頂、
  內容垂直置中，不會被拉成長條；拉矮、拉窄自動縮字不裁切。
  各手機/launcher 格高不同（Nova 由桌面列數決定），可自由拖大小，
  建議寬度拉滿、高度約 2 格。
- **上方本地區**：地名、日期、翻頁鐘（24 小時制）、大溫度、
  直式溫度區間膠囊（低溫在上、橘線、高溫在下）、天氣狀況、
  大天氣圖示，以及體感／降雨機率／日落時間三個資訊膠囊。
  全英文介面、攝氏溫度。
- **下方城市卡**：
  - 在台灣：2 張寬卡，城市自己選。
  - 出國：自動變 3 張，第一張固定台灣（HOME），後面兩張是自選城市；
    回到台灣自動變回 2 張。連同為 UTC+8 的國家（如馬來西亞、新加坡）
    也能靠定位國家正確判斷出國。
  - 每張卡：城市名＋小地標圖示、國家（左）與日期＋時差（右）同一排、
    當地時間，時間旁邊是天氣（圖示＋現在溫度＋狀況，不顯示溫度區間），
    狀況文字底部與時間數字底部切齊。卡片不編號。
- **點按操作**：
  - 點翻頁鐘 → 開啟 Google 時鐘的鬧鐘頁，方便設鬧鐘。
  - 點上方溫度／天氣圖示／狀況文字（左上）→ 立即更新天氣
    （本地＋兩張城市卡），繞過 6 小時排程；來源小標抓取中
    顯示 UPDATING，完成恢復 CWA／Open-Meteo，失敗短暫顯示
    FAILED（保留舊資料）。30 秒內連點不重複抓。
  - 點城市卡 → 開啟城市選擇器，可搜尋任意城市（中文或英文，
    例如「東京」、`Munich`），內建離線城市表＋線上搜尋補充，
    選好立刻更新，不用進設定或編輯器。
- **天氣更新**：每 6 小時自動抓一次（Open-Meteo）。
  換城市、手動更新、時區改變（出國落地）、開機時立即抓；
  抓取失敗約 15 分鐘後重試，不用等滿 6 小時。
  時間每分鐘跳動；日夜配色依當地日出日落在本機即時切換，
  不必等下一次抓天氣。
- **三層卡片視覺**：
  1. 天空時段：黎明／上午／正午／下午／黃金時刻／黃昏／夜晚／深夜，
     八種漸層，太陽小點隨日照進度在卡片上方移動，夜晚換月亮星星。
  2. 天氣質感：雲層、霧帶、毛毛雨、雨絲（依雨量分三級）、暴雨、
     雷雨閃電、冰雹、雪點、霜邊、熱浪、強風弧線、彩虹、極光
     （高緯度夜晚）等裝飾層。
  3. 溫度情緒：0°C 以下結霜冰藍、32°C 以上熱浪橘。
  台灣卡保留暖色識別（白天暖黃、夜晚深琥珀），天氣裝飾照樣顯示。
- **半透明**：面板與卡片半透明，透得出桌布，又不至於在亮桌布上看不清。
- **線上更新**：App 內檢查新版、下載、驗證後安裝（見下方流程），
  覆蓋安裝保留城市設定與 widget 位置，不用移除重放。

## 安裝步驟

1. 從本 repo 的 **Releases** 下載最新 `WorldClockFlip.apk`：
   https://github.com/anson29liu/world-clock-flip/releases
2. 點 APK 安裝。第一次安裝系統會問是否允許「安裝未知應用程式」，
   對你的瀏覽器／檔案管理員允許即可（這是側載 App 的正常步驟）。
3. 長按桌面空白處 → 小工具（Widgets）→ 找到 **World Clock Flip**
   （約 4×2）拖到桌面。Nova Launcher 等第三方桌面同理；
   若格數不同，長按 widget 拖邊框調整，版面會自動適應。
4. 開啟 App，允許**定位權限**：上方本地天氣與「是否出國」的判斷
   需要它。定位只用於查當地天氣與所在國家，不上傳、不追蹤。
   不允許也能用，上方會以預設地點顯示，出國判斷改看時區。
5. 點桌面上的城市卡，搜尋並選你要的兩個城市，完成。

## 使用說明

- **設鬧鐘**：點上方翻頁鐘，直接進時鐘 App 的鬧鐘頁。
- **換城市**：點任一城市卡 → 搜尋（中文／英文皆可）→ 點選即生效，
  天氣立刻重抓。離線時內建城市表仍可選。
- **手動更新天氣**：點 widget 左上溫度或天氣圖示即可
  （或開啟 App 按「Update widget now」）。
  平常不用管，每 6 小時自動更新。
- **出國**：落地後本地時間自動跟著當地走，卡片自動變 3 張
  （台灣第一張）。若剛落地還沒抓到定位，可能先以時區判斷，
  抓到定位後自動修正。

- **裝飾風格**：開啟 App 按「Decor style & custom images」→
  十種內建風格（原版組合／鮮明／極淡／細線／水彩暈染／霓虹夜光／
  剪紙拼貼／漸層光暈／點陣粒子／日系手繪，預設手繪）點選即套用，
  widget 立即更新並記住選擇。
- **自訂裝飾圖**：同一頁下方逐天氣類別匯入自己的圖
  （晴／多雲／雨／毛毛雨／雪／雷雨／冰雹／霧／熱浪／風／彩虹／
  極光／月夜／霜，進階小雨／大雨／星空可選）。
  規則：透明背景 PNG 或 WebP（以檔頭 magic bytes 驗證，JPG/GIF/BMP/SVG/PDF
  與副檔名造假都會被拒絕並說明；透明像素 ≥10% 且四角/邊緣須透明）、單檔 ≤2 MB、
  建議 1080×576、裝飾主體放右上、城市名區留空；
  匯入時有安全區裁切頁（拖曳／縮放、紅框裝飾區、綠框城市名淨空、
  不透明度 30–100%）。自訂圖優先於內建風格，缺圖類別自動用
  目前內建風格；每類可單獨 Reset，也可一鍵清除全部。
- **風格包分享**：「Export my decor pack」匯出 zip 經系統分享傳給朋友；
  對方「Import style pack (.zip)」匯入即套用。zip ≤10 MB，
  內含 decor_rain.png、decor_snow.webp 等檔名對應圖，
  可選 manifest.json（name／opacity／files 對應表）；
  未知類別忽略，路徑穿越、重複 entry、非圖片檔整包拒絕；
  entry ≤40、解壓後總量 ≤20 MB（zip bomb 防護），寫入路徑一律由白名單類別自組。
- **檢查更新**：開啟 App 會自動檢查一次，也可按
  「Check for updates」手動檢查。

- **CWA 天氣（台灣限定）**：中央氣象署只涵蓋台灣鄉鎮市區，人在國外不用設定，
  國外城市一律維持 Open-Meteo。填入自己的免費授權碼後，在台灣時本地天氣改用
  氣象署鄉鎮預報（逐 3 小時：溫度、體感、降雨機率、天氣現象）；未填、出國或
  抓取失敗自動退回 Open-Meteo，widget 上有 CWA / Open-Meteo 來源小標。授權碼以 AndroidKeyStore
  AES-GCM 加密存放在排除備份的檔案；鄉鎮匹配不到、或授權碼被拒
  （401，24 小時後或重新儲存/測試才再試）時，自動維持 Open-Meteo。
  申請教學：1) 到 https://opendata.cwa.gov.tw 註冊會員（免費）；
  2) 完成信箱驗證後登入，在「會員專區」取得授權碼；
  3) 打開 app 捲到「CWA Weather (Taiwan only)」貼上授權碼，按 Save，
  再按 Test 確認連線成功。授權碼只存在你的手機、永遠不寫進公開程式碼，
  請勿分享或截圖外傳；更新授權碼後舊碼失效，記得回 app 貼新碼。

## 線上更新流程

```
開啟 App / 按「Check for updates」
  → 抓 version.json（versionCode / versionName / apkUrl / sha256 / 更新說明）
  → 版號比已安裝新？→ 跳提示（含更新說明）
  → 下載 APK 到 App 私有目錄
  → 驗 SHA-256（不符就丟棄、不安裝）；系統也會驗簽章，
    簽章不同裝不上去
  → PackageInstaller 安裝（同 package、同簽章覆蓋，
    設定與 widget 位置保留）
```

- **首次授權**：第一次線上更新前，系統要求授權本 App
  「允許安裝未知應用程式」，App 會引導到設定頁，授權一次即可，
  之後不用再授權。
- **免點擊條件**：Android 12 以上，自我更新有條件可以免按確認
  （已授權安裝來源、系統判定符合條件時）。App 會主動要求免點擊；
  若系統仍要求確認，會自動跳出系統安裝畫面，按一次「更新」即可。
  首次自我更新較可能需要按確認，之後才可能免點擊，以實機為準。
- 更新失敗（沒網路、檔案驗證不過）不會影響現有版本，稍後再試即可。

## 公開策略（為什麼 repo 是公開的）

- 自動更新**不一定要公開原始碼**，但 App 必須在**不登入**的情況下
  抓得到 `version.json` 與 APK，所以「下載端點」必須公開可讀。
- 私人 repo 需要在 App 內嵌存取 token，token 可被從 APK 抽出，
  等於把鑰匙發給所有人，不建議。
- 本專案**完整公開**（原始碼＋本 README＋`version.json`＋Releases APK），
  免費分享。唯一不上傳的是簽章金鑰與個人設定：
  APK 內沒有任何個人設定（城市、定位都在各自手機裡）。

## 常見問題

- **選取器裡的預覽長什麼樣？** 預覽是專用範例版面（範例城市與天氣），
  實際放上桌面後會換成你的定位與自選城市。
- **Nova Launcher 格數不對？** 預設約 4×2 寬扁版；Nova 的格高
  由桌面列數決定，不同手機型號給的高度不同。長按拖邊框調整即可：
  拉高卡片不會跟著拉長（內容置中留白），太矮時資訊膠囊列先隱藏。
  已放置的舊版 widget 更新後不會自動縮小，手動拖矮或移除重放即可。
- **放上去變 4×3 或需要拉高？** 部分 launcher 的 2 格高度只有
  約 110–135dp，比本 widget 的緊湊內容還矮，系統可能改給 4×3
  或需要手動拉高一點。這是各 launcher 格高差異，不是故障；
  版面會依實際高度強力微縮，拉到約 180dp 以上顯示最完整。
- **更新後 widget 還在嗎？** 在。同簽章覆蓋安裝保留設定與位置，
  更新後 widget 自動重繪，不用移除重放。
- **什麼情況要移除重放？** 只有大改版（例如格數改變、版面結構不相容）
  或桌面快取舊尺寸異常時，才需要移除後重新拖出。
- **天氣多久更新？** 每 6 小時；換城市、落地換時區、開機、
  手動更新會立即抓。天氣狀況最多可能舊 6 小時（例如剛下雨
  卡片還沒變色），但日夜配色是即時的。
- **定位權限一定要給嗎？** 不給也能用，但上方天氣是預設地點，
  且同為 UTC+8 的國家出國時可能不會自動變 3 張卡。
- **點翻頁鐘沒開鬧鐘？** 需要手機有 Google 時鐘（或支援
  「顯示鬧鐘」意圖的時鐘 App）。

## 版本紀錄

格式：`## vX.Y（YYYY-MM-DD）`＋條列變更；`version.json` 的
`releaseNotes` 放同一段摘要，App 更新提示會顯示。

## 技術備註

- 響應式目前以 onAppWidgetOptionsChanged 讀實際寬高、App 端量測縮字實作；長期可評估 Android 12+ RemoteViews SizeF map 多版面方案，現階段不做（維護成本與 Nova 相容性未驗證）。
- 不使用 XML autoSize（RemoteViews 支援不可靠），縮字一律 App 端 setTextViewTextSize。


## v1.15（2026-12-28）

- CWA 天氣自填金鑰（台灣限定）：填入免費氣象署授權碼後，在台灣本地天氣改用
  鄉鎮預報（F-D0047，逐 3 小時）；未填／出國／失敗自動 Open-Meteo。
  Header 帶法、金鑰只存手機、widget 來源小標。

## v1.14（2026-12-28）

- 內建十種天氣裝飾風格選擇（原版組合／鮮明／極淡／細線／水彩暈染／霓虹夜光／剪紙拼貼／漸層光暈／點陣粒子／日系手繪預設），App 內 Decor Style 頁點選即套用並持久化，widget 立即更新；素材由 make_decor_styles.py 批次產出（9 風格 × 18 類別，128 色量化）
- 自訂匯入：14 類別 + 4 進階，SAF 選透明 PNG/WebP（magic bytes 白名單、透明像素 ≥10%＋四角/邊緣檢查、降採樣驗證防 OOM、單檔 ≤2 MB），安全區裁切頁（拖曳／縮放、紅綠框、不透明度 30–100%），正規化存 App 私有目錄（最長邊 540 WebP），逐類 Reset／全清
- Fallback：自訂優先，缺圖用目前內建風格，換風格不影響自訂
- 風格包 zip 匯入（manifest.json 可選、檔名對應、未知忽略、路徑穿越／重複 entry／非圖片拒絕、entry ≤40、解壓後 ≤20 MB、zip ≤10 MB，寫入路徑白名單自組）與匯出分享（唯讀 ContentProvider，canonical 路徑邊界檢查、單檔授權）
- Widget 渲染：內建 setImageViewResource（靜態 DecorRes R 映射，gen_decor_res.py 產生，附 shrinkResources keep 規則），自訂 setImageViewBitmap 壓 180×96 並快取（複合鍵 mtime+size+opacity），三卡總和遠低於 binder 上限
- 修復點城市卡閃退：PickerActivity 的 ArrayAdapter 改用四參數建構子並傳入 R.id.picker_item_text（三參數版假設版面根節點是 TextView，會對 item_picker.xml 的 LinearLayout 根節點轉型失敗而閃退，選城市畫面無法開啟）

## v1.13（2026-12-28）
- Gemini 成品驗證修正：padding 單位 dpToPx、明確天氣狀態決定裝飾、極矮高度預算、動態堆疊門檻、FEELS 簡寫保留、decor 維持 270px PNG（WebP 實測較大）

- 日系手繪天氣裝飾：三層系統 decor 與天氣圖示全換手繪抖動筆觸（雲、太陽、雨絲、雪花、閃電、霧帶、熱浪、極光、月亮），單層不疊加，卡片右上對齊城市列
- 城市名上方橘線移除，卡片內容上移；緊湊卡高約 98dp，時間底距卡底約 8dp，底部空白去掉
- 翻頁鐘放大（76×94dp 基準）、數字置中；大溫度與直式膠囊（32×66）同步
- 狀況旁顯示體感溫度（OVERCAST · FEELS 14°）
- 三卡天氣維持塞在時間右邊縮小版，極窄才垂直堆疊

## v1.12（2026-12-27）

- 預設改寬扁緊湊版（約 4×2）：上區＋緊湊城市卡，無光暈舞台，資訊膠囊高度夠才顯示
- 拉高時卡片高度封頂（約 182dp）、內容垂直置中留白，不再被拉成長條；舞台只在夠高時適度出現
- 金色時段等暖色漸層柔化，避免整卡橘紅過飽和
- 矮高度（180dp）上區與卡片容器同步微縮不裁切；面板背景只包內容區，留白不誤觸

## v1.11（2026-12-27）

- 修正窄寬 Nova 格子版面：響應式以寬度為主要縮放因子（窄 <300dp／正常 300–360／寬 >360），高度只封頂不放大
- 所有文字依實際欄寬量測動態縮字：位置名、大溫度、城市名、國家單行不截斷，直式膠囊縮小不消失
- 卡片時間列保底完整顯示，天氣欄同步縮放，狀況底與時間底切齊

## v1.10（2026-12-27）
- 線上更新來源指向公開 repo（anson29liu/world-clock-flip）的 version.json
- 完整原始碼與文件公開，免費分享

## v1.9（2026-12-27）
- 4×4 響應式版面：依實際高度調整字級/間距/資訊列，耐拉高縮矮
- 專用 widget 預覽版面（範例資料），主版面佔位改乾淨載入狀態
- App 內線上更新（檢查 version.json、下載驗 SHA-256、PackageInstaller）

## v1.8（2026-12-27）
- 改 4×4 版型，卡片中段光暈天氣舞台

## v1.7（2026-12-27）
- 耐拉高版面、半透明可讀性、國家/度數不被切、太陽點不壓字、底部對齊

## v1.6（2026-12-27）
- 直式溫度區間、卡片天氣移到時間旁（無溫度區間）、國家左日期右
- 三層卡片視覺（天空時段 × 天氣質感 × 溫度情緒）
- 天氣每 6 小時抓取，日夜依日出日落本機切換

---

## 發布者備忘（維護者看，朋友可略過）

### 發布原則
- repo 公開：原始碼＋README＋version.json＋Releases APK。
- 簽章金鑰、個人資料、私人城市設定**絕不**上傳（.gitignore 已擋 keystore）。
- `Config.java` 的 `UPDATE_JSON_URL` 指向
  https://raw.githubusercontent.com/anson29liu/world-clock-flip/main/version.json

### 每次發新版
1. 改版號（versionCode +1、versionName），建置 APK
   （同 package、同簽章，設定與 widget 位置才保留）。
2. GitHub 建 Release（tag 如 `v1.10`），上傳 `WorldClockFlip.apk`，
   複製 asset 下載 URL。
3. 產生 version.json（腳本自動讀版號、算 SHA-256）：
   ```
   python3 make_version_json.py \
     --apk ../your_files/WorldClockFlip.apk \
     --apk-url https://github.com/anson29liu/world-clock-flip/releases/download/v1.10/WorldClockFlip.apk \
     --notes "這版改了什麼" \
     --out version.json
   ```
4. 把 `version.json` commit 到 repo 根目錄
   （raw URL：`https://raw.githubusercontent.com/anson29liu/world-clock-flip/main/version.json`），
   或更新 Release asset（二選一，App 常數指向哪個就維護哪個）。
5. 手機開 App 驗證能抓到新版提示。

## v1.18 (2026-12-29)

- 穩定性：每 widget 獨立 PendingIntent 與小標狀態、elapsed 時間防抖、attempt 序號（被取代的舊抓取不能覆蓋新資料）、天氣資料全有全無提交（失敗保留完整舊資料）、8 秒 FAILED 以非精確 alarm 加 attempt 比對清除、goAsync 背景抓取。
- 點上方溫度／天氣圖示／狀況文字／來源小標，立即更新天氣（本地 CWA／Open-Meteo 加兩張城市卡），繞過 6 小時排程；小標抓取中顯示 UPDATING、失敗短暫顯示 FAILED（保留舊資料），30 秒內連點防抖不重複抓。翻頁鐘鬧鐘與城市卡選城市不變。

## v1.17 (2026-12-28)

- CWA 設定 Test 與 widget 改走同一條鄉鎮解析路徑；Geocoder 失敗或回臺灣省等不可用縣市時，改用座標最近鄉鎮的縣市 dataset，不再默默代入高雄。
- Test 結果附診斷行：座標（小數 2 位）、座標來源/年齡、判定縣市、Geocoder 候選、最近鄉鎮與距離、dataset 編號，可截圖回報、不含授權碼；取不到定位或在國外會明說（仍驗證授權碼本身）。
- 相容氣象署大寫資料標籤（Locations/LocationName/ElementValue 具名欄位）與現行小寫格式。

## v1.16 (2026-12-28)

- 修復竹北等地 CWA 鄉鎮匹配失敗（Geocoder 回英文地名或鄰近縣市）：名稱匹配失敗改座標最近鄉鎮，8km 門檻內才採用（同縣市優先，跨縣市須明顯較近），超過退 Open-Meteo 不誤配；Test 顯示匹配到的縣市鄉鎮。
- 新 App icon：翻頁鐘雙卡＋手繪太陽（adaptive + round icon）。
