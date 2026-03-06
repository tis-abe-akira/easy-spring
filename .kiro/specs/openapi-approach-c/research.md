# Research & Design Decisions

---
**Purpose**: Approach C（OpenAPI デザインファースト・モデルのみ生成）導入における調査記録と設計判断の根拠を残す。

---

## Summary
- **Feature**: `openapi-approach-c`
- **Discovery Scope**: Extension（既存 Spring Boot REST API への OpenAPI 統合）
- **Key Findings**:
  - `UserServiceTest` が `UserController.RegisterUserCommand`（内部 record）を直接参照しており、`UserRegisterRequest`（生成 DTO）への変更時に同テストの更新が必要
  - `UserControllerDecodeTest` は `any()` matcher を使うため型変更の影響を受けない
  - 統合テストは HTTP レベル検証のみのため型変更に対して完全に透明
  - springdoc + カスタム yaml 連携には `springdoc.swagger-ui.url=/openapi.yaml` + 静的リソース配置が最もシンプル
  - 生成 DTO を既存の `UserResponse` と衝突させないため、生成対象を `UserRegisterRequest` のみに絞る（`modelsToGenerate` 設定）

---

## Research Log

### UserService と UserController の型依存関係

- **Context**: `UserService.register()` の引数型が `UserController.RegisterUserCommand`（内部 record）になっており、これを生成 DTO に変更する影響範囲を調査。
- **Sources Consulted**: `UserController.java`, `UserService.java`, `UserServiceTest.java`, `UserControllerDecodeTest.java`
- **Findings**:
  - `UserServiceTest` は `UserController.RegisterUserCommand` / `UserController.Name` / `UserController.Email` / `UserController.Age` を直接インスタンス化している（L34-39）
  - `UserControllerDecodeTest` は `when(userService.register(any()))` で型非依存（L32）
  - 4 つの統合テストはすべて HTTP レスポンスのみ検証
- **Implications**: `UserService.register()` のシグネチャ変更と同時に `UserServiceTest` を `UserRegisterRequest` を使うよう書き換える必要がある。これはテスト失敗ではなく計画的なテスト更新。

### openapi-generator-maven-plugin のモデル選択設定

- **Context**: `UserResponse` が既存 record として存在するため、同名クラスを生成するとコンパイルエラーが発生する。
- **Findings**:
  - `<modelsToGenerate>UserRegisterRequest</modelsToGenerate>` で生成対象を単一モデルに絞り込める
  - `<modelPackage>com.example.easyspring.openapi</modelPackage>` で生成クラスを専用パッケージに分離してクラス名衝突を完全に回避できる
- **Implications**: `UserResponse` は openapi.yaml に定義するが生成はしない（Swagger UI のスキーマ表示のみに使用）。

### springdoc-openapi と カスタム yaml の連携

- **Context**: コードファースト自動スキャンを無効にし、手書き openapi.yaml を Swagger UI のソースとして使いたい。
- **Findings**:
  - `springdoc.swagger-ui.url=/openapi.yaml` を設定すると Swagger UI がその URL を仕様ソースとして使用する
  - `src/main/resources/static/openapi.yaml` に配置すると Spring Boot のデフォルト静的リソースサーブで `/openapi.yaml` として公開される
  - `springdoc.api-docs.enabled=false` でコードスキャンによる自動生成を無効化し、yaml との二重管理を防ぐ
- **Implications**: yaml の配置場所は `src/main/resources/static/` が最も設定量が少ない。

### openapi-generator の Spring Boot 3 対応設定

- **Context**: Java 21+ / Spring Boot 3.x での Record 対応と Jakarta 名前空間への対応が必要。
- **Findings**:
  - `<useSpringBoot3>true</useSpringBoot3>` で `javax.*` → `jakarta.*` 変換が有効になる
  - `<useJakartaEe>true</useJakartaEe>` も同様の効果
  - Record 生成は `<useRecords>true</useRecords>` で有効化できる（raoh の `new UserRegisterRequest(name, email, age)` コンストラクタ呼び出しとの整合性に影響）
- **Implications**: Record を使うと `UserRegisterRequest` の `.name()`, `.email()`, `.age()` がアクセサになる。Setter ベース（通常クラス）の場合は `.getName()`, `.getEmail()`, `.getAge()`。raoh デコーダの `.map()` 実装方法が変わるため、Record か通常クラスかを設計時に確定する必要がある。→ **Record を選択**: 既存コードのスタイル（`UserResponse` も record）との一貫性のため。

---

## Architecture Pattern Evaluation

| Option | Description | Strengths | Risks / Limitations | Notes |
|--------|-------------|-----------|---------------------|-------|
| Approach A（コードファースト springdoc） | 既存コードにアノテーション追記 | 変更量最小 | ドキュメント用スキーマとデコーダの二重管理 | 今回は非採用 |
| Approach B（デザインファースト・API生成） | yaml → コントローラーインターフェース生成 | yaml が唯一の真実 | raoh との根本的なインピーダンスミスマッチ | 今回は非採用 |
| **Approach C（デザインファースト・モデルのみ生成）** | yaml → DTO のみ生成、コントローラーは raoh パターン維持 | 役割分離が明確、raoh と共存できる | 生成 DTO と yaml のバリデーション制約は依然二重管理 | **採用** |

---

## Design Decisions

### Decision: `UserRegisterRequest` を Java Record として生成する

- **Context**: openapi-generator は通常クラス（getter/setter）または Record の両方を生成できる。
- **Alternatives Considered**:
  1. 通常クラス（getter/setter）— `getUserRegisterRequest.getName()` でアクセス
  2. Java Record — `userRegisterRequest.name()` でアクセス
- **Selected Approach**: `<useRecords>true</useRecords>` を設定して Record 生成
- **Rationale**: 既存の `UserResponse record` と一貫したスタイル。raoh の `.map(t -> new UserRegisterRequest(name, email, age))` コンストラクタ呼び出しがシンプル。
- **Trade-offs**: Record は immutable なので Jackson のデシリアライズ設定に注意（生成コードは自動対応するはず）
- **Follow-up**: `mvn compile` 後に生成クラスのコンストラクタシグネチャを確認し、raoh `.map()` のラムダを調整。

### Decision: 生成 DTO のパッケージを `com.example.easyspring.openapi` に分離

- **Context**: `UserResponse` と `UserRegisterRequest` の両方を `com.example.easyspring.user` に置くと既存クラスと名前衝突リスクがある。
- **Selected Approach**: `<modelPackage>com.example.easyspring.openapi</modelPackage>`
- **Rationale**: 生成コードと手書きコードの境界を明確にし、将来の追加モデルも一箇所に集約できる。

### Decision: `UserResponse` は生成しない

- **Context**: `UserResponse` は既存の手書き record。yaml に定義はするが生成はしない。
- **Selected Approach**: `<modelsToGenerate>UserRegisterRequest</modelsToGenerate>`
- **Rationale**: 既存テスト・サービスへの影響を最小化。今回のゴールは「入力 DTO の Single Source of Truth を yaml に移す」こと。

---

## Risks & Mitigations

- `UserServiceTest` の型変更 — 計画的なテスト更新（1ファイル変更）で対処、テスト数は維持
- openapi-generator バージョン互換性 — 最新安定版（7.x）を明示してバージョンを固定
- Record コンストラクタのフィールド順序 — openapi.yaml のプロパティ順序と生成コンストラクタの引数順序が一致することをコンパイル後に検証
- springdoc の自動スキャンが yaml を上書きするリスク — `springdoc.api-docs.enabled=false` で明示的に無効化

---

## References

- openapi-generator-maven-plugin 公式ドキュメント（Spring generator）
- springdoc-openapi ドキュメント（カスタム yaml 使用）
- raoh 公式ドキュメント（combine / map API）
