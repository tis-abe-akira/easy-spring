# Design Document: openapi-approach-c

## Overview

本機能は、既存の raoh + Querydsl + Spring Boot REST API に対して OpenAPI Approach C（デザインファースト・モデルのみ生成）を導入する。
`openapi.yaml` を API 仕様の唯一の真実（Single Source of Truth）として確立し、`openapi-generator-maven-plugin` でリクエスト DTO のみをコンパイル時に自動生成する。raoh デコーダのバリデーションロジックはコードに残し、springdoc-openapi で Swagger UI を提供する。

**Purpose**: openapi.yaml への仕様集約・生成 DTO による重複排除・Swagger UI による API 可視化を開発者とAPI利用者に提供する。
**Users**: API 設計者（仕様変更の一元管理）・開発者（DTO 自動生成による手書き削減）・API 利用者（Swagger UI でのインタラクティブ確認）。
**Impact**: `UserController.RegisterUserCommand`（内部 record）を廃止し、生成 `UserRegisterRequest` に置き換える。`UserService.register()` のシグネチャが変更される。

### Goals

- `openapi.yaml` を仕様の唯一の真実として確立する
- `UserRegisterRequest` DTO をコンパイル時に自動生成し、手書き定義を排除する
- raoh のバリデーションロジック（trim / nonBlank / email / range）をコードに保持する
- `/swagger-ui.html` で Swagger UI を提供し、yaml の内容と一致させる
- 既存 32 テストがすべて PASS する状態を維持する

### Non-Goals

- `UserResponse` の生成 DTO 化（既存 record を維持）
- raoh バリデーション制約の yaml への移行（意図的に raoh 側に残す）
- クライアント SDK の自動生成（将来対応）
- 認証・認可の追加

---

## Requirements Traceability

| 要件 | 概要 | コンポーネント | インターフェース | フロー |
|------|------|--------------|----------------|--------|
| 1.1–1.5 | openapi.yaml によるAPI仕様定義 | OpenApiSpec | yaml スキーマ | — |
| 2.1–2.5 | openapi-generator による DTO 生成 | OpenApiGeneratorPlugin, UserRegisterRequest | mvn compile | ビルドフロー |
| 3.1–3.6 | raoh デコーダと生成 DTO の統合 | UserController, UserService | `register(UserRegisterRequest)` | リクエスト処理フロー |
| 4.1–4.5 | Swagger UI 提供 | SpringdocConfig, OpenApiSpec | HTTP GET /swagger-ui.html | — |
| 5.1–5.5 | 既存テスト GREEN 保証 | UserController, UserService, UserServiceTest | — | テスト実行フロー |

---

## Architecture

### Existing Architecture Analysis

現在のアーキテクチャは以下の通り：

- **Controller 層**: `UserController` — `@RequestBody JsonNode body` を受け取り、raoh デコーダで内部 record（`RegisterUserCommand`）に変換
- **Service 層**: `UserService` — `RegisterUserCommand` を受け取り `User` エンティティを永続化
- **ドメイン層**: `User` エンティティ + `UserRepository`（QuerydslPredicateExecutor）
- 既存テスト群は Controller レイヤー（MockMvc）・Service 単体・統合テストに分離されている

変更対象: `UserController` の内部 record `RegisterUserCommand` を廃止し `UserRegisterRequest`（生成 DTO）に置き換える。`UserService.register()` のシグネチャも連動して変更する。

### Architecture Pattern & Boundary Map

```mermaid
graph TB
    subgraph ビルド時
        OASpec[openapi.yaml]
        Generator[openapi-generator-maven-plugin]
        GenDTO[UserRegisterRequest - 生成]
        OASpec --> Generator --> GenDTO
    end

    subgraph ランタイム
        Client[HTTP クライアント]
        Controller[UserController]
        RaohDecoder[raoh デコーダ]
        Service[UserService]
        Repo[UserRepository]
        DB[H2 DB]

        Client -->|POST /users JsonNode| Controller
        Controller --> RaohDecoder
        RaohDecoder -->|OK: UserRegisterRequest| Service
        RaohDecoder -->|Err: Issues| Controller
        Controller -->|400 エラー詳細| Client
        Service --> Repo --> DB
        Service -->|UserResponse| Controller -->|201| Client
    end

    subgraph Swagger UI
        Browser[ブラウザ]
        SpringdocUI[springdoc Swagger UI]
        StaticYaml[静的リソース openapi.yaml]
        Browser --> SpringdocUI --> StaticYaml
    end

    GenDTO -.->|コンパイル依存| RaohDecoder
    OASpec -.->|仕様の唯一の真実| StaticYaml
```

**Architecture Integration**:
- Selected pattern: ビルド時コード生成 + ランタイム raoh バリデーション（責務分離）
- Domain/feature boundaries: yaml が「何を受け取るか」の契約、raoh が「どう検証するか」の実装
- Existing patterns preserved: raoh デコーダパターン、QueryDSL 検索、`@RequestBody JsonNode` スタイル
- New components rationale: `OpenApiGeneratorPlugin`（DTO 自動生成）、`SpringdocConfig`（Swagger UI）
- Steering compliance: ドメイン集中・省力化のコンセプトに合致

### Technology Stack

| Layer | Choice / Version | Role | Notes |
|-------|-----------------|------|-------|
| API Spec | openapi.yaml (OpenAPI 3.0) | 仕様の唯一の真実 | `src/main/resources/static/` に配置 |
| DTO 生成 | openapi-generator-maven-plugin 7.x | コンパイル時 DTO 生成 | `generateApis=false`, `useRecords=true` |
| Swagger UI | springdoc-openapi-starter-webmvc-ui 2.8.x | Swagger UI + 静的 yaml サーブ | `api-docs.enabled=false` |
| バリデーション | raoh 0.1.0 | 入力デコード・バリデーション | 変更なし |
| Backend | Spring Boot 3.5.7 + Java 25 | REST API 実行基盤 | 変更なし |

---

## System Flows

### リクエスト処理フロー（raoh + 生成 DTO）

```mermaid
sequenceDiagram
    participant C as HTTP クライアント
    participant UC as UserController
    participant RD as raoh デコーダ
    participant US as UserService
    participant UR as UserRepository

    C->>UC: POST /users {name, email, age}
    UC->>RD: command().decode(body, Path.ROOT)
    RD->>RD: field name trim nonBlank
    RD->>RD: field email format check
    RD->>RD: field age range 0-150
    alt バリデーション成功
        RD-->>UC: Ok - UserRegisterRequest
        UC->>US: register(UserRegisterRequest)
        US->>UR: save(User)
        UR-->>US: saved User
        US-->>UC: UserResponse
        UC-->>C: 201 Created UserResponse
    else バリデーション失敗
        RD-->>UC: Err - Issues
        UC-->>C: 400 Bad Request エラー詳細
    end
```

---

## Components and Interfaces

| Component | Domain/Layer | Intent | Req Coverage | Key Dependencies | Contracts |
|-----------|-------------|--------|-------------|-----------------|-----------|
| OpenApiSpec | 仕様 | API 仕様の唯一の真実として機能する yaml ファイル | 1.1–1.5, 4.3 | — | API |
| OpenApiGeneratorPlugin | ビルド | `UserRegisterRequest` をコンパイル時に生成する | 2.1–2.5 | openapi.yaml | Batch |
| UserRegisterRequest（生成） | openapi パッケージ | リクエスト DTO として raoh デコーダと UserService を接続する | 2.2, 3.1, 3.6 | openapi-generator | Service |
| UserController（変更） | Controller 層 | raoh デコーダで JsonNode を UserRegisterRequest に変換する | 3.1–3.5 | raoh, UserService | API, Service |
| UserService（変更） | Service 層 | UserRegisterRequest を受け取り User を永続化する | 3.6, 5.3 | UserRepository | Service |
| SpringdocConfig | インフラ | Swagger UI を `/swagger-ui.html` で提供し yaml をソースとする | 4.1–4.5 | springdoc-openapi | API |

---

### 仕様層

#### OpenApiSpec

| Field | Detail |
|-------|--------|
| Intent | `POST /users` と `GET /users` の API 仕様、および `UserRegisterRequest`・`UserResponse` スキーマを単一 yaml ファイルに定義する |
| Requirements | 1.1, 1.2, 1.3, 1.4, 1.5 |

**Responsibilities & Constraints**
- `paths` セクションに `POST /users`・`GET /users` を定義する
- `components/schemas` に `UserRegisterRequest`（name: string, email: string, age: integer）と `UserResponse`（id: integer, name: string, email: string, age: integer）を定義する
- `UserRegisterRequest` のフィールド定義が openapi-generator の生成 Record のコンストラクタ引数順序を決定するため、順序（name → email → age）を固定する

**Dependencies**
- Outbound: openapi-generator-maven-plugin — yaml を入力として DTO を生成する（P0）
- Outbound: springdoc Swagger UI — 静的リソースとして `/openapi.yaml` でサーブされる（P1）

**Contracts**: API [x]

##### API Contract

| Method | Endpoint | Request | Response | Errors |
|--------|----------|---------|----------|--------|
| POST | /users | UserRegisterRequest（name, email, age） | UserResponse（id, name, email, age） | 400（バリデーションエラー） |
| GET | /users | クエリパラメータ: name, minAge, maxAge | UserResponse[] | — |

**Implementation Notes**
- 配置場所: `src/main/resources/static/openapi.yaml`（Spring Boot の静的リソースとして自動公開）
- openapi-generator の `inputSpec` でもこのパスを参照する

---

### ビルド層

#### OpenApiGeneratorPlugin

| Field | Detail |
|-------|--------|
| Intent | `mvn compile` 時に openapi.yaml から `UserRegisterRequest` Java Record を `target/generated-sources/openapi/` に生成する |
| Requirements | 2.1, 2.2, 2.3, 2.4, 2.5 |

**Responsibilities & Constraints**
- `generateModels=true`, `generateApis=false` を必須とする（コントローラーインターフェースは生成しない）
- `modelsToGenerate=UserRegisterRequest` で生成対象を単一モデルに絞る（`UserResponse` との名前衝突回避）
- 生成パッケージを `com.example.easyspring.openapi` に固定する
- `useRecords=true` で Java Record として生成する（既存コードスタイルとの一貫性）
- `useSpringBoot3=true` で Jakarta 名前空間を使用する

**Dependencies**
- Inbound: openapi.yaml — 仕様ソース（P0）
- External: openapi-generator-maven-plugin 7.x — コード生成エンジン（P0）

**Contracts**: Batch [x]

##### Batch / Job Contract
- Trigger: `mvn compile` フェーズ（`generate-sources` ライフサイクル）
- Input / validation: `src/main/resources/static/openapi.yaml`（OpenAPI 3.0 形式）
- Output / destination: `target/generated-sources/openapi/com/example/easyspring/openapi/UserRegisterRequest.java`
- Idempotency & recovery: 冪等（毎回上書き生成）、yaml が不正な場合はビルドが fail する

**Implementation Notes**
- Integration: `pom.xml` の `<build><plugins>` に追加。既存 querydsl-apt プラグインと共存
- Validation: `mvn compile` 実行後、`target/generated-sources/openapi/` にファイルが生成されることを確認
- Risks: Record コンストラクタの引数順序が yaml プロパティ定義順に依存するため、yaml の `properties` 順序（name → email → age）を変更しないこと

---

### アプリケーション層

#### UserController（変更）

| Field | Detail |
|-------|--------|
| Intent | raoh デコーダの `.map()` ターゲットを内部 `RegisterUserCommand` から生成 `UserRegisterRequest` に変更する |
| Requirements | 3.1, 3.2, 3.3, 3.4, 3.5 |

**Responsibilities & Constraints**
- 内部 record `RegisterUserCommand` を削除する
- `command()` デコーダの返り型を `JsonDecoder<UserRegisterRequest>` に変更する
- `Name`・`Email`・`Age` 内部 value object は raoh デコーダの中間型として保持する（変更不要）
- バリデーション責務（nonBlank / email / range）は raoh デコーダに維持する

**Dependencies**
- Inbound: HTTP クライアント — `POST /users` リクエスト（P0）
- Outbound: UserService — `register(UserRegisterRequest)` を呼び出す（P0）
- External: raoh 0.1.0 — `JsonDecoder`, `combine`, `field` API（P0）
- External: UserRegisterRequest（生成 DTO）— `.map()` のターゲット型（P0）

**Contracts**: API [x] / Service [x]

##### Service Interface
```java
// 変更後の command() デコーダシグネチャ
private static JsonDecoder<UserRegisterRequest> command();

// 変更後の register エンドポイント
ResponseEntity<?> register(@RequestBody JsonNode body);
// Ok<UserRegisterRequest> → 201 Created + UserResponse
// Err<UserRegisterRequest> → 400 Bad Request + {issues, errors}
```
- Preconditions: `JsonNode body` が JSON オブジェクトであること
- Postconditions: `Ok` の場合 `userService.register()` を呼び出す
- Invariants: raoh デコーダのバリデーションルール（trim / nonBlank / email / range 0–150）は変更しない

**Implementation Notes**
- Integration: `import com.example.easyspring.openapi.UserRegisterRequest;` を追加
- Validation: `.map(t -> new UserRegisterRequest(t._1().value(), t._2().value(), t._3().value()))` を使用（raoh の combine が返す tuple 型に合わせて調整）
- Risks: raoh の combine 3-tuple API のシグネチャ（`._1()`, `._2()`, `._3()` 等）を実装時に確認すること

---

#### UserService（変更）

| Field | Detail |
|-------|--------|
| Intent | `register()` のパラメータ型を `RegisterUserCommand` から `UserRegisterRequest` に変更する |
| Requirements | 3.6, 5.3 |

**Responsibilities & Constraints**
- `register(UserRegisterRequest request)` としてシグネチャを変更する
- `User` エンティティへのマッピングは `request.name()`, `request.email()`, `request.age()` を使用する（Record アクセサ）
- ビジネスロジックの変更は不要

**Dependencies**
- Inbound: UserController — `UserRegisterRequest` を受け取る（P0）
- Outbound: UserRepository — `User` を永続化する（P0）

**Contracts**: Service [x]

##### Service Interface
```java
// 変更後のシグネチャ
public UserResponse register(UserRegisterRequest request);
```
- Preconditions: `request` の全フィールドが非 null であること（raoh デコーダが保証）
- Postconditions: `User` エンティティが永続化され `UserResponse` が返される

**Implementation Notes**
- Integration: `UserServiceTest` も合わせて `UserRegisterRequest` を使うよう更新する（計画的なテスト更新）
- Risks: `UserServiceTest` が `UserController.RegisterUserCommand` を直接参照しており、このテストの更新が必要（テスト数は維持）

---

### インフラ層

#### SpringdocConfig

| Field | Detail |
|-------|--------|
| Intent | `/swagger-ui.html` で Swagger UI を提供し、`openapi.yaml` を仕様ソースとして連結する |
| Requirements | 4.1, 4.2, 4.3, 4.4, 4.5 |

**Responsibilities & Constraints**
- コードスキャンによる API ドキュメント自動生成を無効化する（`springdoc.api-docs.enabled=false`）
- Swagger UI のソース URL を静的 yaml に固定する（`springdoc.swagger-ui.url=/openapi.yaml`）

**Dependencies**
- External: springdoc-openapi-starter-webmvc-ui 2.8.x（P0）
- Inbound: openapi.yaml — 静的リソースとして `/openapi.yaml` で公開済み（P0）

**Contracts**: API [x]

##### API Contract

| Method | Endpoint | Request | Response | Errors |
|--------|----------|---------|----------|--------|
| GET | /swagger-ui.html | — | Swagger UI HTML | — |
| GET | /openapi.yaml | — | OpenAPI 仕様 yaml | — |

**Implementation Notes**
- Integration: `application.properties` に以下を追加
  ```properties
  springdoc.swagger-ui.url=/openapi.yaml
  springdoc.api-docs.enabled=false
  ```
- Risks: springdoc の自動スキャンが有効のままだと yaml と自動生成ドキュメントが混在するため `api-docs.enabled=false` を必須とする

---

## Data Models

### Domain Model

変更なし。`User` エンティティ（id, name, email, age）・`UserRepository`・`UserResponse`（既存 record）はすべてそのまま維持する。

### Logical Data Model

生成される `UserRegisterRequest` は以下のフィールドを持つ Java Record：

```
UserRegisterRequest
├── name:  String  (非 null, raoh により非空・トリム済みが保証)
├── email: String  (非 null, raoh により email 形式が保証)
└── age:   Integer (非 null, raoh により 0–150 が保証)
```

### Data Contracts & Integration

**API Data Transfer**

```yaml
# openapi.yaml の主要スキーマ定義
UserRegisterRequest:
  type: object
  required: [name, email, age]
  properties:
    name:
      type: string
    email:
      type: string
      format: email
    age:
      type: integer
      minimum: 0
      maximum: 150

UserResponse:
  type: object
  properties:
    id:
      type: integer
      format: int64
    name:
      type: string
    email:
      type: string
    age:
      type: integer
```

---

## Error Handling

### Error Strategy

raoh デコーダによるバリデーションエラーは既存の `errorBody()` メソッドで処理する。変更なし。

### Error Categories and Responses

**User Errors (400)**:
- name が空白 → `issues` 配列に `nonBlank` エラー
- email が不正形式 → `issues` 配列に `email` エラー
- age が範囲外（< 0 または > 150）→ `issues` 配列に `range` エラー

**System Errors (500)**:
- `GlobalExceptionHandler` が未処理例外を捕捉し `{"message": "An unexpected error occurred"}` を返す（変更なし）

---

## Testing Strategy

### Unit Tests（変更あり）

- `UserControllerDecodeTest`（4 件）: `any()` matcher 使用のため型変更後も変更不要
- `UserServiceTest`（1 件）: `UserController.RegisterUserCommand` → `UserRegisterRequest` の使用に更新が必要

### Integration Tests（変更なし）

- `UserRegistrationIntegrationTest`（4 件）: HTTP レベル検証のため型変更に透明
- `UserSearchIntegrationTest`（複数件）: 影響なし

### Build Verification

- `mvn compile` で `target/generated-sources/openapi/com/example/easyspring/openapi/UserRegisterRequest.java` が生成されることを確認
- `mvn test` で 32 件すべて PASS を確認

### Swagger UI Verification

- `http://localhost:8080/swagger-ui.html` にアクセスし、`POST /users` と `GET /users` が表示されることを確認
- `UserRegisterRequest` のスキーマが name / email / age フィールドを含むことを確認

---

## Migration Strategy

既存システムへの段階的変更：

1. `pom.xml` に openapi-generator-maven-plugin と springdoc を追加
2. `src/main/resources/static/openapi.yaml` を作成（`UserRegisterRequest` と `UserResponse` スキーマ定義）
3. `mvn compile` で `UserRegisterRequest` 生成を確認
4. `UserController.command()` のデコーダを `UserRegisterRequest` 対応に変更（`RegisterUserCommand` 削除）
5. `UserService.register()` のパラメータ型を変更
6. `UserServiceTest` を `UserRegisterRequest` を使うよう更新
7. `application.properties` に springdoc 設定を追加
8. `mvn test` で 32 件全 PASS を確認
9. Swagger UI 表示を目視確認

ロールバック: git の変更を取り消すことで即座に元の状態に戻せる（ビルド成果物のみの変更）
