# Implementation Plan

## 前提

- タスク 1 は必須先行。タスク 2 はタスク 1 と並行実行可能（別ファイル）。
- タスク 3（ビルド確認）はタスク 1・2 が完了してから実行する。
- タスク 4・5・7 は順次実行。タスク 6 はタスク 1.2 完了後にタスク 4・5 と並行可能（別ファイル）。
- タスク 8 は全変更が揃ってから実行する最終確認タスク。

---

- [ ] 1. pom.xml に openapi-generator と springdoc の依存関係を追加する

- [x] 1.1 openapi-generator-maven-plugin の設定を pom.xml に追加する
  - `openapi-generator-maven-plugin`（7.x 系）を `<build><plugins>` に追加する
  - `<generateModels>true</generateModels>`、`<generateApis>false</generateApis>` を設定してコントローラー生成を無効にする
  - `<modelsToGenerate>UserRegisterRequest</modelsToGenerate>` で生成対象を単一モデルに絞る
  - `<modelPackage>com.example.easyspring.openapi</modelPackage>` で生成クラスを専用パッケージに配置する
  - `<useSpringBoot3>true</useSpringBoot3>` と `<useRecords>true</useRecords>` を設定する
  - `<inputSpec>` に `src/main/resources/static/openapi.yaml` のパスを指定する
  - _Requirements: 2.1_

- [x] 1.2 springdoc-openapi-starter-webmvc-ui の依存を pom.xml に追加する
  - `springdoc-openapi-starter-webmvc-ui`（2.8.x 系）を `<dependencies>` に追加する
  - バージョンを明示して固定する
  - _Requirements: 4.1_

---

- [ ] 2. (P) openapi.yaml で API 仕様を定義する（タスク 1 と並行実行可能）

- [x] 2.1 (P) エンドポイント定義と UserRegisterRequest スキーマを記述する
  - `src/main/resources/static/openapi.yaml` を新規作成する（静的リソースとして自動公開される配置）
  - `openapi: 3.0.x` ヘッダーと API タイトル・バージョン情報を記述する
  - `paths` セクションに `POST /users` エンドポイントを定義し、`UserRegisterRequest` を requestBody に参照させる
  - `paths` セクションに `GET /users` エンドポイントを定義し、クエリパラメータ（name, minAge, maxAge）を記述する
  - `components/schemas` に `UserRegisterRequest`（プロパティ順: name → email → age）を定義する
  - _Requirements: 1.1, 1.2, 1.3_

- [x] 2.2 (P) UserResponse スキーマとレスポンス定義を追加する
  - `components/schemas` に `UserResponse`（id, name, email, age）を定義する
  - `POST /users` のレスポンス（201 Created）と `GET /users` のレスポンス（200 OK）に `UserResponse` を参照させる
  - 400 エラーレスポンスのスキーマも定義する
  - _Requirements: 1.2, 1.4, 1.5_

---

- [x] 3. ビルドを実行して UserRegisterRequest が生成されることを確認する
  - `mvn compile` を実行する
  - `target/generated-sources/openapi/com/example/easyspring/openapi/UserRegisterRequest.java` が生成されていることを確認する
  - 生成クラスが `name`・`email`・`age` フィールドを持つ Java Record であることを確認する
  - コンパイルエラーが発生している場合は openapi.yaml のスキーマ定義または pom.xml の設定を修正する
  - _Requirements: 2.2, 2.3, 2.4_

---

- [x] 4. UserController の raoh デコーダを生成 DTO に対応させる

- [x] 4.1 RegisterUserCommand を廃止して UserRegisterRequest への変換に切り替える
  - `RegisterUserCommand` 内部 record を削除する
  - `command()` デコーダの返り型を `JsonDecoder<UserRegisterRequest>` に変更する
  - `combine()` の `.map()` で生成 DTO のコンストラクタ（Record）を呼び出してインスタンスを生成するよう書き換える
  - `name()`, `email()`, `age()` の中間 value object（内部 record）はデコーダの中間型として維持する
  - `register()` エンドポイントの `switch` 式が `UserRegisterRequest` を扱うよう更新する
  - _Requirements: 3.1, 3.2, 3.3, 3.4, 3.5_

---

- [x] 5. UserService の register メソッドを生成 DTO に対応させる
  - `register()` のパラメータ型を `UserRegisterRequest` に変更する
  - `User` エンティティへのマッピングで Record アクセサ（`.name()`, `.email()`, `.age()`）を使う
  - ビジネスロジック・永続化処理は変更しない
  - _Requirements: 3.6_

---

- [x] 6. (P) application.properties に springdoc の設定を追加する（タスク 4・5 と並行実行可能）
  - `springdoc.swagger-ui.url=/openapi.yaml` を設定して静的 yaml を Swagger UI のソースに指定する
  - `springdoc.api-docs.enabled=false` を設定してコードスキャン自動生成を無効にする
  - _Requirements: 4.2, 4.3, 4.4, 4.5_

---

- [x] 7. UserServiceTest を生成 DTO を使うよう更新する
  - テスト内の `UserController.RegisterUserCommand`・`UserController.Name`・`UserController.Email`・`UserController.Age` の参照を `UserRegisterRequest` に変更する
  - `UserRegisterRequest` のコンストラクタを使ってテストデータを組み立てる
  - テストの検証ロジック（assertThat の各項目）は変更しない
  - _Requirements: 5.3_

---

- [x] 8. 全テスト実行と Swagger UI の動作確認を行う

- [x] 8.1 mvn test を実行して 32 件全 PASS を確認する
  - `mvn test` を実行する
  - `UserControllerDecodeTest`（4 件）・`UserServiceTest`（1 件）・統合テスト群を含む全 32 件が PASS することを確認する
  - 失敗テストがある場合は当該タスク（4〜7）に戻って修正する
  - _Requirements: 5.1, 5.2, 5.4, 5.5_

- [x] 8.2 アプリケーションを起動して Swagger UI の表示内容を確認する
  - アプリケーションを起動する
  - `http://localhost:8080/swagger-ui.html` にアクセスして Swagger UI が表示されることを確認する
  - `POST /users`・`GET /users` のエンドポイントが表示されていることを確認する
  - `UserRegisterRequest` スキーマに name・email・age フィールドが含まれていることを確認する
  - _Requirements: 2.5, 4.2, 4.3, 4.4_
