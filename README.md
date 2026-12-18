# アプリ開発

沖縄みらいAI＆IT専門学校が観光産業の課題解決に繋がるユーザアプリを制作するためのリポジトリ

## Maven モジュール構成

`Tourism_app` 直下の `spot/`、`currency/`、`language/`、`receipt/` が4つの機能モジュールです。`kakeibo/` は認証・支出管理を含む起動アプリで、各機能モジュールを読み込んで一つのWebアプリとして動作します。4機能はビルド単位で分離されていますが、ログイン・DB・画面遷移は共有します。

```text
Tourism_app/
├── spot/       # 観光スポット・旅行プラン
├── currency/   # 為替レート・通貨換算
├── language/   # 言語設定・翻訳・共通セッション情報
├── receipt/    # レシートOCR（Amazon Textract）
└── kakeibo/    # 起動アプリ、認証、家計簿、共通画面
```

## ホーム・ログイン・家計簿の統合アプリ

実行する Maven プロジェクトは `kakeibo` です。ZIP 内のホーム・ログイン・新規登録・言語選択の画面をこのアプリへ統合しています。
添付に含まれていた別の教材用 `shop` プロジェクト、ビルド済みファイル、PC 固有の DB 設定は取り込んでいません。

### Eclipse / VS Code

JDK 25 以上を使用してください。Eclipse では「既存 Maven プロジェクトのインポート」でリポジトリ直下の `pom.xml` を選択します。
VS Code ではリポジトリルートを開き、Java 拡張機能を使用します。
起動クラスは `com.example.kakeibo.KakeiboApplication` です。

ローカル開発では既定の `local` プロファイルで Oracle XE に接続します。Oracle のパスワードは
Git 管理外の `application-local.properties` に設定してください。テストは別の H2 データベースを使用します。

```sh
# Linux / macOS
sh kakeibo/mvnw -f pom.xml -pl kakeibo -am -DskipTests install
sh kakeibo/mvnw -f pom.xml -pl kakeibo spring-boot:run
# Windows PowerShell
# .\kakeibo\mvnw.cmd -f pom.xml -pl kakeibo -am -DskipTests install
# .\kakeibo\mvnw.cmd -f pom.xml -pl kakeibo spring-boot:run
```

ブラウザで `http://localhost:8080/` を開きます。起動画面 → 言語選択 → 新規登録 → ログイン → ホームと進めます。
ホームからは次の画面へ進めます。

- レシート家計簿：`/receipts/scan` で画像を Amazon Textract に送り、品目・金額・日付・カテゴリの候補を読み取ります。内容を確認・修正して支出登録できます。AWS 認証情報と `textract:AnalyzeDocument` 権限、`AWS_REGION`（既定 `ap-northeast-1`）が必要です。画像はAWSへ送信され、利用料金が発生する場合があります。AWS認証情報はGitに登録しないでください。ローカルではAWS CLIの名前付きプロファイル、またはIAMロールを使ってください。品目名はレシート上部の会社名・店舗名を使い、店名が「領収書」の上にある場合はその上の文字、見出しが一番上にある場合はその下の店名を読み取ります。品目名にはブランド名だけを使い、後ろの行にある「○○店」のような支店名は含めません。店名が「は」のように3文字以下で読めた場合は、下の行とつないで店名にします。金額は明示的な「合計」を最優先、次に「合」、最後に「計」の順で取得します（「小計」は使いません）。「言十」のような誤認識や「¥5188%」のように金額と税率が連結された場合にも対応します。カテゴリは店舗名・商品名から自動判定します。読み取れない場合は画面から手入力で登録できます。
- スポット：スポット一覧・詳細（見本データ 2 件）
- 為替レート：通貨換算画面（`/currency`）。Frankfurter API から1日1回取得し、DBに保存したレートを表示します。取得できない場合は保存済みレートまたは参考値を使います
- 言語選択：選択をセッションに保存し、翻訳メッセージを切り替えます
- マイページ：共通の下部ナビから開けます（ログイン中の利用者情報を表示）

### DB とログイン

新規登録は既存設計の `users` テーブル（`username`, `email`, `password_hash`）を使います。パスワードは BCrypt で保存します。
ログイン後の支出識別子は `user-<users.id>` です。以前の `dev-device-001` や `demo-device-001` の支出は自動移行しません。
他人の支出の表示・変更・削除を防ぎ、フォーム送信には CSRF 検証を行います。
支出一覧の「内容を確認・編集」から、誤って重複登録した支出を削除できます（確認ダイアログ付き）。

Oracle を使用する場合は既定の `local` プロファイルを使い、既存の `db/create_tables.sql` を適用した DB を用意します。
既存DBには `db/migrate_expense_currency_rates.sql` も一度実行してください。過去分には通貨ごとの履歴レートが残っていないため、元通貨以外の換算用レートは移行実行時点の保存済みレート（なければ参考レート）で固定されます。
`SPRING_DATASOURCE_URL`、`SPRING_DATASOURCE_USERNAME`、`SPRING_DATASOURCE_PASSWORD` を安全な環境変数等で設定してください。
ZIP 側の `app_users` テーブルは不要です。このPCのOracle XEには `prod` プロファイルで接続し、スキーマの検証まで確認済みです。別サーバーの共有DBを使う場合は、そのDBのホスト名をURLに設定します。

### チーム共有環境での起動

チーム共有用の `prod` プロファイルはOracleへ接続し、スキーマを `validate` します。H2のテスト・開発データは使いません。
アプリを起動するPCまたはサーバーに、共有Oracle DBの接続先とアカウントを環境変数として設定します。パスワードはソースやGitに書かないでください。

```powershell
$env:SPRING_PROFILES_ACTIVE = "prod"
$env:SPRING_DATASOURCE_URL = "jdbc:oracle:thin:@//<共有DBのホスト>:1521/XEPDB1"
$env:SPRING_DATASOURCE_USERNAME = "vita_app_user"
$env:SPRING_DATASOURCE_PASSWORD = "<共有DBのパスワード>"
$env:MAVEN_USER_HOME = "$env:USERPROFILE\.m2"
.\kakeibo\mvnw.cmd -f pom.xml -pl kakeibo -am -DskipTests install
.\kakeibo\mvnw.cmd -f pom.xml -pl kakeibo spring-boot:run
```

起動後はアプリを動かしているPCのIPアドレスを使い、同じネットワーク内から `http://<アプリPCのIP>:8080/` を開きます。PCとネットワークのファイアウォールで、TCP 8080への受信をLAN内に限って許可する必要があります。
校外から利用する場合は、インターネットに公開できるサーバー、到達可能なOracle DB、HTTPSのURLが別途必要です。校内PCとローカルOracle XEのままでは校外から接続できません。

### スポット提案の根拠生成（OpenTripMap / Gemini）

スポット一覧画面（`/spots/results`）では、既存のスコア方式で絞った上位スポット（既定5件）について、
OpenTripMap の半径検索（既定500m、名前が一致する候補が無いときだけ1000m）と詳細（`places/xid/{xid}`）から
説明文・参照URL・人気度（rate）を取得し、Gemini で日本語の提案理由をまとめて生成します。
上位スポット全件を1回の Gemini リクエストにまとめ、同じ条件・同じスポット集合の結果はキャッシュします。

設定項目（APIキーは空を既定値とし、未設定でも起動します）:

| 設定 | 環境変数 | 既定値 | 説明 |
| --- | --- | --- | --- |
| `opentripmap.api-key` | `OPENTRIPMAP_API_KEY` | 空 | OpenTripMap API キー |
| `gemini.api-key` | `GEMINI_API_KEY` | 空 | Gemini API キー |
| `gemini.model` | `GEMINI_MODEL` | `gemini-2.5-flash-lite` | 提案理由の生成モデル |

キーは Git 管理外の `application-local.properties` にも書けます。コードや `application.properties` に直書きしません。
OpenTripMap が対応する言語は en / ru のみ（ja はありません）なので、説明文は英語で取得し、Gemini 側で日本語化します。
英語の原文は画面に表示しません。名前が一致・類似しない候補は採用せず、根拠が取れないスポットは
「根拠情報なし」として既存のタグ＋スコア理由を表示します。キー未設定・API失敗・429（上限超過）時も同様に従来表示へフォールバックします。

#### キー設定後の確認手順（実接続は未確認）

1. Google AI Studio の Rate Limit 画面で、使用モデルの1日あたりの上限回数を確認する。
2. OpenTripMap の API キーを取得する。
3. `application-local.properties` に `opentripmap.api-key=...` と `gemini.api-key=...` を設定する
   （または環境変数 `OPENTRIPMAP_API_KEY` / `GEMINI_API_KEY` を設定する）。必要なら `gemini.model` も変更する。
4. `.\kakeibo\mvnw.cmd -f pom.xml -pl kakeibo -am -DskipTests install` の後、
   `.\kakeibo\mvnw.cmd -f pom.xml -pl kakeibo spring-boot:run` で起動する。
5. ログインして `/spots` から条件（例：那覇市・文化・「歴史を感じたい」）で検索し、
   `/spots/results` に「提案理由」「参照元」リンク、人気度が表示されることを確認する。
6. 同じ条件で再検索し、OpenTripMap / Gemini の利用回数が増えないこと（キャッシュ）を確認する。
7. Gemini の無料枠を使い切った場合（429）に「根拠情報なし」と従来の内訳へフォールバックすることを確認する。

### スマートフォン・ポート転送での利用

スマートフォンからは、同じWi-Fi内なら `http://<アプリPCのIP>:8080/`、VS Codeのポート転送やDev Tunnelsを使う場合は転送されたURLを開きます。

- リダイレクトは相対URLで返します（`server.tomcat.use-relative-redirects=true`）。これがないと、スマートフォンが `http://127.0.0.1:8080/...` へ飛んでしまい「接続できません」になります。
- リバースプロキシの `X-Forwarded-*` を尊重します（`server.forward-headers-strategy=framework`）。
- これらの設定は起動時に読み込まれるため、変更後はアプリを再起動してください。
- レシート画面は「カメラで撮影」と「画像を選択」の両方に対応しています。画像は20MBまでで、送信前に長辺2400px以下へ縮小してJPEGに変換します。HEIC形式はJPEGに変換してから選択してください。

### テスト

```sh
# Run from the repository root
sh kakeibo/mvnw -f pom.xml -pl kakeibo -am verify
# Windows: .\kakeibo\mvnw.cmd -f pom.xml -pl kakeibo -am verify
```

テストは専用のインメモリ H2 を使用します。ログイン・登録失敗、CSRF、ホームから家計簿への遷移、支出のユーザー分離、ログアウトを検証します。

