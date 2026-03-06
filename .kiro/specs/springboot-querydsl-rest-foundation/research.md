# Research & Design Decisions

---
**Purpose**: 設計フェーズにおける調査結果・アーキテクチャ評価・意思決定の根拠を記録する。

---

## Summary

- **Feature**: `springboot-querydsl-rest-foundation`
- **Discovery Scope**: New Feature（グリーンフィールド）
- **Key Findings**:
  - Spring Boot 3.5.7 は Java 25 に対応済み（3.5.5 以降）
  - Querydsl 5.x + Spring Boot 3.x では `jakarta` classifier が必須。`apt-maven-plugin` ではなく `maven-compiler-plugin` の `annotationProcessorPaths` を使う構成が推奨
  - raoh は Maven Central 非公開のため、ソースからローカルビルド（`mvn install`）してローカルリポジトリ経由で参照する必要がある
  - raoh のリクエストパース責務は Controller 層に限定し、Service 層は純粋なビジネスロジックに保つ

---

## Research Log

### Querydsl 5.x + Spring Boot 3.x の Maven 設定

- **Context**: Spring Boot 3.x は Jakarta EE に移行済みで、旧来の `javax` 系クラスが使えなくなっている
- **Sources Consulted**:
  - [Use QuerydslPredicateExecutor | OpenRewrite Docs](https://docs.openrewrite.org/recipes/java/spring/data/migratequerydsljparepository)
  - [Spring Data Extensions :: Spring Data JPA](https://docs.spring.io/spring-data/jpa/reference/repositories/core-extensions.html)
  - [Querydsl querydsl/querydsl Issue #3736](https://github.com/querydsl/querydsl/issues/3736)
- **Findings**:
  - `querydsl-jpa:5.1.0` に `<classifier>jakarta</classifier>` が必要
  - `querydsl-apt:5.1.0:jakarta` を `maven-compiler-plugin` の `annotationProcessorPaths` に追加
  - `apt-maven-plugin` は不要（`maven-compiler-plugin` の annotationProcessor が代替）
  - Q クラスは `target/generated-sources/annotations` に生成される
- **Implications**:
  - pom.xml は `apt-maven-plugin` を使わず `maven-compiler-plugin` ベースの設定とする

### Java 25 + Spring Boot 3.5.7 互換性

- **Context**: raoh ライブラリが Java 25 バイトコードを使用しているため、JDK バージョンの確認が必要
- **Sources Consulted**:
  - [Spring Boot 3.5 Release Notes](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-3.5-Release-Notes)
  - [Spring Boot 3.5.7 available now](https://spring.io/blog/2025/10/23/spring-boot-3-5-7-available-now/)
  - [Document Java 25 support · Issue #47245](https://github.com/spring-projects/spring-boot/issues/47245)
- **Findings**:
  - Spring Boot 3.5.5 以降で Java 25 サポートが明示的に追加された
  - Spring Boot 3.5.7 は Java 25 に完全対応
- **Implications**:
  - pom.xml の `<java.version>25</java.version>` で問題なし

### raoh ライブラリのインテグレーション方法

- **Context**: raoh は Maven Central に公開されておらず、`system` スコープまたはローカルリポジトリ経由での利用が必要
- **Sources Consulted**:
  - [raoh GitHub repository](https://github.com/kawasima/raoh)
  - raoh example pom.xml（system スコープで `../../target/raoh-0.1.0-SNAPSHOT.jar` を参照）
- **Findings**:
  - raoh 公式 example は `system` スコープ + 相対パスで JAR 参照
  - `mvn install` でローカルリポジトリに登録すれば通常の依存関係として扱える（推奨）
  - raoh の主要 API: `Decoder<I,T>`, `Result<T>` (sealed: `Ok<T>`, `Err<T>`), `Issues`, `Issue`, `Path`, `MessageResolver`
  - JSON 処理用: `net.unit8.raoh.json.JsonDecoder`, `net.unit8.raoh.json.JsonDecoders.*`
- **Implications**:
  - 開発セットアップ手順として「raoh をクローンして `mvn install`」が前提条件
  - pom.xml では `system` スコープを使わず通常依存として定義（ポータビリティ向上）

---

## Architecture Pattern Evaluation

| Option | Description | Strengths | Risks / Limitations | Notes |
|--------|-------------|-----------|---------------------|-------|
| **Layered Architecture（採用）** | Controller → Service → Repository の標準的 Spring レイヤー構造 | Spring のデフォルト思想と一致、チームへの学習コストが低い、各層の責務が明確 | 複雑なドメインには不向き | 今回はシンプルな CRUD + 検索なので適切 |
| Hexagonal Architecture | Ports & Adapters パターン | テスタビリティが高い、インフラ非依存のコア | オーバーエンジニアリングになりやすい | 今回のスコープには過剰 |
| Transaction Script | ビジネスロジックをコントローラに直書き | シンプル | 拡張性が低い、テスト困難 | 不採用 |

---

## Design Decisions

### Decision: raoh の責務範囲を Controller 層に限定

- **Context**: raoh は「parse-don't-validate」ライブラリで、境界での入力パースを担当する
- **Alternatives Considered**:
  1. Service 層でも raoh を使う
  2. Controller 層のみで raoh を使い、Service 層には型済みオブジェクトを渡す
- **Selected Approach**: Controller 層でのみ raoh を使用し、パース済みの `RegisterUserCommand` を Service に渡す
- **Rationale**: Service 層を raoh 依存から分離することで、テスタビリティと関心の分離を保つ
- **Trade-offs**: Controller がやや複雑になるが、Service の純粋性を保てる
- **Follow-up**: `RegisterUserCommand` は record として定義し、不変オブジェクトとして扱う

### Decision: Querydsl Q クラス生成に maven-compiler-plugin を使用

- **Context**: Spring Boot 3.x + Querydsl 5.x の Jakarta EE 対応
- **Alternatives Considered**:
  1. `apt-maven-plugin` (旧来の方法)
  2. `maven-compiler-plugin` の `annotationProcessorPaths`（推奨）
- **Selected Approach**: `maven-compiler-plugin` の `annotationProcessorPaths` を使用
- **Rationale**: 公式推奨、追加プラグイン不要、Maven ライフサイクルに自然に統合
- **Trade-offs**: なし（明確に優れた選択）
- **Follow-up**: `jakarta.persistence-api` も annotationProcessorPaths に含める必要がある

### Decision: UserController に登録・検索エンドポイントを統合

- **Context**: `/users` エンドポイントを POST（登録）と GET（検索）で共有
- **Alternatives Considered**:
  1. `RegisterUserController` と `SearchUserController` に分離
  2. `UserController` に統合
- **Selected Approach**: `UserController` として統合（`@RequestMapping("/users")`）
- **Rationale**: 同一リソースに対する操作は同一コントローラで管理するのが REST の慣習
- **Trade-offs**: コントローラが2責務を持つが、今回の規模では適切

---

## Risks & Mitigations

- **raoh 依存** — 0.1.0 は Maven Central に公開済み（安定版）。API 変更時は pom.xml のバージョン更新で対応
- **Java 25 環境整備** — 開発者全員が JDK 25 をインストールしている必要がある。README にセットアップ手順を記載して対応
- **H2 インメモリ DB** — アプリ再起動でデータがリセットされる。開発・テスト用途に限定し、本番化時は外部 DB に移行する設計を考慮すること

---

## References

- [raoh GitHub](https://github.com/kawasima/raoh) — ライブラリ本体とサンプル実装
- [raoh RegisterUserController 参考実装](https://github.com/kawasima/raoh/blob/main/examples/spring/src/main/java/net/unit8/raoh/examples/spring/user/RegisterUserController.java)
- [Spring Data JPA - Querydsl Extensions](https://docs.spring.io/spring-data/jpa/reference/repositories/core-extensions.html)
- [Spring Boot 3.5 Release Notes](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-3.5-Release-Notes)
- [Spring Boot 3.5.7 available now](https://spring.io/blog/2025/10/23/spring-boot-3-5-7-available-now/)
