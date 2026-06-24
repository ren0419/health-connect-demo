# HealthConnect Demo

AndroidのHealth Connect APIを使ってヘルスデータを取得するデモアプリです。

## デモ

<details>
<summary>Google_Pixel9a</summary>
<p align="center">
  <img width="250" height="500" alt="screen-20260624-150427-1782281053212" src="https://github.com/user-attachments/assets/ffe57189-304e-4841-9d73-9e9304c45465" />
</p>

</details>


## 画面構成

| 画面 | クラス | 説明 |
|------|--------|------|
| メイン画面 | `MainActivity` | 「HealthConnectへ接続」ボタンを中央に表示 |
| ヘルスデータ画面 | `HealthDataActivity` | 歩数・心拍数・睡眠・体重をカード形式で表示 |

---

## 動作要件

| 項目 | 要件 |
|------|------|
| minSdk | 26（Android 8.0）以上 |
| compileSdk | 36.1 |
| Health Connect アプリ | 端末にインストール済みであること |
| 対象端末 | 実機推奨（エミュレータはHealth Connect非対応） |

---

## 依存ライブラリ

`gradle/libs.versions.toml` に定義：

```toml
[versions]
healthConnect = "1.1.0-rc01"
appcompat     = "1.7.0"
material      = "1.12.0"

[libraries]
health-connect = { group = "androidx.health.connect", name = "connect-client", version.ref = "healthConnect" }
```

`app/build.gradle.kts` に追加：

```kotlin
implementation(libs.health.connect)
```

> **注意**: `core-ktx` は compileSdk 36 と合わせるため `1.16.0` を使用。`1.19.0` 以降は compileSdk 37 以上が必要。

---

## AndroidManifest.xml の設定

Health Connect連携には以下の **3種類の設定** がすべて必要です。

### 1. パーミッション宣言

取得したいデータ種別ごとに `<uses-permission>` を追加します。

```xml
<uses-permission android:name="android.permission.health.READ_STEPS" />
<uses-permission android:name="android.permission.health.READ_HEART_RATE" />
<uses-permission android:name="android.permission.health.READ_SLEEP" />
<uses-permission android:name="android.permission.health.READ_WEIGHT" />
```

利用可能な主なパーミッション：

| パーミッション | データ種別 |
|----------------|------------|
| `health.READ_STEPS` | 歩数 |
| `health.READ_HEART_RATE` | 心拍数 |
| `health.READ_SLEEP` | 睡眠 |
| `health.READ_WEIGHT` | 体重 |
| `health.READ_DISTANCE` | 移動距離 |
| `health.READ_CALORIES_BURNED` | 消費カロリー |
| `health.READ_BLOOD_PRESSURE` | 血圧 |
| `health.READ_BLOOD_GLUCOSE` | 血糖値 |
| `health.READ_OXYGEN_SATURATION` | 血中酸素濃度 |

### 2. `<queries>` 宣言

Health Connectアプリの存在確認（インストール判定）に必要です。`<application>` タグの **外側・上** に記述します。

```xml
<queries>
    <package android:name="com.google.android.apps.healthdata" />
</queries>
```

### 3. Activity の intent-filter（必須・2つ）

パーミッションダイアログを表示するために、以下の **2つのintent-filter** をActivityに追加しないとパーミッションダイアログが表示されず即座に拒否されます。

```xml
<activity android:name=".MainActivity" ...>

    <!-- Health Connectがプライバシーポリシー画面の存在を確認するため必須 -->
    <intent-filter>
        <action android:name="androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE" />
    </intent-filter>

    <!-- パーミッション使用状況の表示に必要（これがないとパーミッション要求が即拒否される） -->
    <intent-filter>
        <action android:name="android.intent.action.VIEW_PERMISSION_USAGE" />
        <category android:name="android.intent.category.HEALTH_PERMISSIONS" />
    </intent-filter>

</activity>
```

> この2つのintent-filterがないと、パーミッションダイアログが一切表示されず「アクセス権限が拒否されました」となります。

---

## パーミッション要求のコード

### NG: 通常の `RequestMultiplePermissions` は使えない

```kotlin
// これはHealth Connectでは動作しない
registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { ... }
```

### OK: `PermissionController.createRequestPermissionResultContract()` を使う

```kotlin
import androidx.health.connect.client.PermissionController

private val requestPermissionsLauncher = registerForActivityResult(
    PermissionController.createRequestPermissionResultContract()
) { granted: Set<String> ->
    if (granted.isNotEmpty()) {
        // データ取得処理
    }
}
```

### パーミッション確認から要求までの流れ

```kotlin
private fun checkPermissionsAndFetch() {
    lifecycleScope.launch {
        val granted = healthConnectClient.permissionController.getGrantedPermissions()
        val hasAny = PERMISSIONS.any { it in granted }
        if (hasAny) {
            fetchHealthData()
        } else {
            requestPermissionsLauncher.launch(PERMISSIONS)
        }
    }
}
```

> `requestPermissionsLauncher.launch()` は `onResume()` 以降に呼ぶこと。`onCreate()` から直接呼ぶとダイアログが表示されない場合があります。

---

## SDK利用可否チェック

接続ボタン押下時にHealth ConnectのSDK状態を確認します。

```kotlin
when (HealthConnectClient.getSdkStatus(this)) {
    HealthConnectClient.SDK_UNAVAILABLE -> {
        // Health Connectが端末非対応
    }
    HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> {
        // Health Connectアプリが未インストール → Play Storeへ誘導
    }
    HealthConnectClient.SDK_AVAILABLE -> {
        // 利用可能 → 画面遷移
        startActivity(Intent(this, HealthDataActivity::class.java))
    }
}
```

---

## クライアントの初期化

`HealthConnectClient` はデータ取得・パーミッション操作のエントリーポイントです。

```kotlin
import androidx.health.connect.client.HealthConnectClient

class HealthDataActivity : AppCompatActivity() {

    private lateinit var healthConnectClient: HealthConnectClient

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // getOrCreate() でシングルトンインスタンスを取得
        healthConnectClient = HealthConnectClient.getOrCreate(this)
    }
}
```

> `getOrCreate()` はアプリプロセス内でインスタンスを使い回すため、毎回 `new` する必要はありません。

### 初期化前に SDK の利用可否を確認する

`getOrCreate()` を呼ぶ前に、必ず SDK の状態を確認してください。Health Connect が未インストールの状態で `getOrCreate()` を呼ぶと例外が発生します。

```kotlin
val status = HealthConnectClient.getSdkStatus(context)
if (status == HealthConnectClient.SDK_AVAILABLE) {
    val client = HealthConnectClient.getOrCreate(context)
    // 以降の処理
}
```

---

## ハマりポイントまとめ

| 症状 | 原因 | 対処 |
|------|------|------|
| パーミッションダイアログが出ず即拒否 | `VIEW_PERMISSION_USAGE` intent-filterがない | Manifestに2つのintent-filterを追加 |
| パーミッション要求が動作しない | `RequestMultiplePermissions` を使っている | `PermissionController.createRequestPermissionResultContract()` を使う |
