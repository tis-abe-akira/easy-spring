# Requirements Document

## Project Description (Input)
このプロジェクト（raoh + Querydsl + Spring Boot REST API）に OpenAPI を導入する。
アプローチとして Approach C（デザインファースト・モデルのみ生成）を採用する。

具体的には：
- `openapi.yaml` を Single Source of Truth としてAPI仕様を定義する
- `openapi-generator-maven-plugin` でモデルクラス（DTO）のみ生成（`generateApis=false`）
- raoh デコーダの `.map()` ターゲットを生成 DTO に変更する
- `springdoc-openapi` を追加して Swagger UI を提供する
- 既存の 32 テストが引き続き全 GREEN であることを保証する

---

## Introduction

本仕様は、既存の raoh + Querydsl ベース Spring Boot REST API に対して OpenAPI（Approach C: デザインファースト・モデルのみ生成）を導入するための要件を定義する。
openapi.yaml を API 仕様の唯一の真実（Single Source of Truth）とし、openapi-generator-maven-plugin によるモデルクラス（DTO）自動生成・springdoc-openapi による Swagger UI 提供・raoh デコーダとの統合を実現する。

---

## Requirements

### 要件 1: openapi.yaml による API 仕様定義

**Objective:** API 設計者として、openapi.yaml にすべての API 仕様を集約したい。そうすることで、仕様変更が一箇所の修正で完結し、ドリフトが発生しにくくなる。

#### Acceptance Criteria
1. The Easy Spring API shall `src/main/resources/openapi.yaml` にユーザー登録エンドポイント（`POST /users`）の仕様を定義する。
2. The Easy Spring API shall `src/main/resources/openapi.yaml` にユーザー検索エンドポイント（`GET /users`）の仕様を定義する。
3. The Easy Spring API shall `openapi.yaml` の `components/schemas` に `UserRegisterRequest`（name, email, age フィールド）を定義する。
4. The Easy Spring API shall `openapi.yaml` の `components/schemas` に `UserResponse`（id, name, email, age フィールド）を定義する。
5. When `openapi.yaml` を修正した場合, the Easy Spring API shall `mvn compile` 実行時に新しい内容が自動的に反映される。

---

### 要件 2: openapi-generator-maven-plugin によるモデルクラス（DTO）生成

**Objective:** 開発者として、openapi.yaml からモデルクラスを自動生成したい。そうすることで、DTO の手動定義を排除し yaml を変更するだけで DTO が更新される状態を実現できる。

#### Acceptance Criteria
1. The Easy Spring API shall `pom.xml` に `openapi-generator-maven-plugin` を追加し、`generateModels=true`・`generateApis=false` で設定する。
2. When `mvn compile` を実行した場合, the Easy Spring API shall `target/generated-sources/openapi/` に `UserRegisterRequest` クラスを生成する。
3. When `mvn compile` を実行した場合, the Easy Spring API shall 生成された `UserRegisterRequest` が `name`（String）・`email`（String）・`age`（Integer）フィールドを保持する。
4. The Easy Spring API shall 生成されたモデルクラスを `com.example.easyspring` のコンパイルクラスパスで利用可能にする。
5. If `openapi.yaml` にフィールドを追加した場合, the Easy Spring API shall 再コンパイル時に生成済みモデルクラスへそのフィールドが自動追加される。

---

### 要件 3: raoh デコーダと生成 DTO の統合

**Objective:** 開発者として、raoh デコーダの `.map()` ターゲットを生成 DTO に変更したい。そうすることで、raoh によるバリデーションロジックを維持しつつ DTO の重複定義を排除できる。

#### Acceptance Criteria
1. The Easy Spring API shall `UserController` の `command()` デコーダが生成された `UserRegisterRequest` を `.map()` ターゲットとして使用する。
2. While raoh デコーダが入力を処理している場合, the Easy Spring API shall name の空白トリム・非空チェックを行う。
3. While raoh デコーダが入力を処理している場合, the Easy Spring API shall email の形式バリデーションを行う。
4. While raoh デコーダが入力を処理している場合, the Easy Spring API shall age の範囲チェック（0 以上 150 以下）を行う。
5. If raoh デコーダがバリデーションエラーを検出した場合, the Easy Spring API shall HTTP 400 レスポンスとエラー詳細を返す（既存挙動を維持）。
6. The Easy Spring API shall `UserService.register()` が生成 DTO（`UserRegisterRequest`）を受け取るよう更新する。

---

### 要件 4: springdoc-openapi による Swagger UI 提供

**Objective:** API 利用者として、ブラウザから Swagger UI にアクセスしたい。そうすることで、コードを読まずに API 仕様を確認・試用できる。

#### Acceptance Criteria
1. The Easy Spring API shall `pom.xml` に `springdoc-openapi-starter-webmvc-ui` を追加する。
2. When アプリケーションを起動した場合, the Easy Spring API shall `http://localhost:8080/swagger-ui.html` で Swagger UI を提供する。
3. When Swagger UI にアクセスした場合, the Easy Spring API shall `openapi.yaml` の内容（エンドポイント・スキーマ）と一致した仕様を表示する。
4. Where Swagger UI が有効な場合, the Easy Spring API shall `POST /users` および `GET /users` のエンドポイントが UI 上に表示される。
5. The Easy Spring API shall `springdoc` の設定で `openapi.yaml` を仕様ソースとして指定する（コードファースト自動スキャンは無効）。

---

### 要件 5: 既存テストの継続的 GREEN 保証

**Objective:** 開発者として、OpenAPI 導入後も既存のすべてのテストが GREEN であることを保証したい。そうすることで、リグレッションなしに機能追加できたと確認できる。

#### Acceptance Criteria
1. The Easy Spring API shall `mvn test` 実行時に既存 32 テストがすべて PASS する。
2. When `UserController` の raoh デコーダを生成 DTO を使うよう変更した場合, the Easy Spring API shall `UserControllerDecodeTest` の全テストケースが引き続き PASS する。
3. When `UserService.register()` のシグネチャを変更した場合, the Easy Spring API shall `UserServiceTest` の全テストケースが引き続き PASS する。
4. If openapi-generator の生成コードがコンパイルエラーを引き起こした場合, the Easy Spring API shall ビルドが失敗し開発者に問題が即座に通知される。
5. The Easy Spring API shall 統合テスト（`UserRegistrationIntegrationTest`・`UserSearchIntegrationTest`）が既存と同一の振る舞いを示す。
