# Requirements Document

## Project Description (Input)
SpringBootでRestControllerを使う。ただし、https://github.com/kawasima/raoh を使う（主に HTTP リクエストのパース・バリデーション部分）。
参考実装: https://github.com/kawasima/raoh/blob/main/examples/spring/src/main/java/net/unit8/raoh/examples/spring/user/RegisterUserController.java

Querydslを以下のように使って基盤を作りたいです。

QuerydslPredicateExecutor を使った Spring Data JPA との統合により、
リポジトリインターフェースに一行書き足すだけで、Predicate を受け取るメソッドが追加される。

### リポジトリ定義
```java
public interface UserRepository extends JpaRepository<User, Long>, QuerydslPredicateExecutor<User> {
    // save() や findById() に加えて、Querydslの Predicate を受け取るメソッドが追加される
}
```

### サービス層での利用例
```java
@Service
@RequiredArgsConstructor
public class UserService {
    private final UserRepository userRepository;

    public Iterable<User> search(String name, Integer age) {
        QUser user = QUser.user;
        BooleanBuilder builder = new BooleanBuilder();

        if (name != null) {
            builder.and(user.name.containsIgnoreCase(name)); // 部分一致
        }
        if (age != null) {
            builder.and(user.age.goe(age)); // age >= ?
        }

        return userRepository.findAll(builder);
    }
}
```

- Spring Boot: 3.5.7系
- ビルドツール: Maven
- DB: H2（インメモリ）
- Java: 25（raoh ライブラリが Java 25 バイトコードを使用）

---

## Introduction

本ドキュメントは、Spring Boot 3.5.7 + raoh + Querydsl + Spring Data JPA を用いたユーザー管理 REST API 基盤の要件を定義する。
HTTP リクエストの受け取りとバリデーションには raoh ライブラリの「parse-don't-validate」アプローチを採用し、
柔軟な検索には QuerydslPredicateExecutor を活用する。

---

## Requirements

### 要件 1: プロジェクト基盤セットアップ

**Objective:** 開発者として、Spring Boot 3.5.7 + Maven + H2 + raoh の構成でプロジェクトを立ち上げたい。これにより、ローカルで即座に動作確認できる開発環境を得る。

#### Acceptance Criteria

1. The REST API Foundation shall Spring Boot 3.5.7 系を使用し、Maven の `pom.xml` で依存関係を管理する。
2. The REST API Foundation shall Java 25 を使用する（raoh ライブラリが Java 25 バイトコードを要求するため）。
3. The REST API Foundation shall H2 インメモリデータベースを使用し、アプリケーション起動時に自動的にスキーマを生成する。
4. The REST API Foundation shall `spring-boot-starter-web`、`spring-boot-starter-data-jpa`、`querydsl-jpa`、`h2` を pom.xml の依存関係に含む。
5. The REST API Foundation shall raoh（`net.unit8:raoh:0.1.0-SNAPSHOT`）を GitHub からクローンしてローカルビルド（`mvn install`）し、Maven のローカルリポジトリ経由で依存解決する。
6. When アプリケーションが起動する, the REST API Foundation shall H2 コンソール（`/h2-console`）へアクセス可能な状態になる。
7. The REST API Foundation shall Querydsl の APT（Annotation Processing Tool）による Q クラス自動生成が Maven ビルド時に実行される。

---

### 要件 2: ユーザーエンティティとリポジトリ

**Objective:** 開発者として、JPA エンティティと Querydsl 対応リポジトリを持ちたい。これにより、型安全なクエリ構築基盤を実現する。

#### Acceptance Criteria

1. The REST API Foundation shall `User` エンティティに `id`（主キー、自動採番）、`name`（文字列）、`age`（整数）、`email`（文字列）フィールドを持つ。
2. The REST API Foundation shall `UserRepository` が `JpaRepository<User, Long>` と `QuerydslPredicateExecutor<User>` を継承したインターフェースとして定義される。
3. When Maven ビルドが実行される, the REST API Foundation shall `QUser` クラスが `target/generated-sources` に自動生成される。
4. The REST API Foundation shall `UserRepository` が追加メソッドなしで `findAll(Predicate)` を呼び出せる。

---

### 要件 3: ユーザー登録 REST API（raoh によるリクエストパース）

**Objective:** API クライアントとして、POST リクエストでユーザーを登録したい。これにより、raoh の Decoder パターンを通じてバリデーション済みのデータのみ永続化される。

#### Acceptance Criteria

1. When POST `/users` リクエストが送信される, the REST API Foundation shall `@RequestBody JsonNode body` でリクエストボディを受け取り、raoh の `Decoder<JsonNode, RegisterUserCommand>` でパースする。
2. The REST API Foundation shall Spring の `@Valid` / `@Validated` を使用せず、raoh の `Decoder` パターン（`combine(field(...), ...).apply(...)` または `.flatMap(...)`）でバリデーションロジックを実装する。
3. When raoh の `Decoder` が `Ok<RegisterUserCommand>` を返す, the REST API Foundation shall `User` エンティティを H2 データベースに保存し、登録されたユーザー情報（id 含む）を HTTP 201 Created で返す。
4. When raoh の `Decoder` が `Err<RegisterUserCommand>` を返す, the REST API Foundation shall raoh の `Issues` と `MessageResolver` を使用してエラー詳細を構築し、HTTP 400 Bad Request で返す。
5. If リクエストボディに `name` または `email` が含まれない, then the REST API Foundation shall raoh の `Issues` 経由でフィールドパス付きエラーを返す。
6. If `age` が 0 以下または 150 を超える値である, then the REST API Foundation shall raoh の `int_().range(0, 150)` デコーダーによるエラーを返す。
7. The REST API Foundation shall `Content-Type: application/json` でリクエストとレスポンスを処理する。

---

### 要件 4: ユーザー検索 REST API（Querydsl 動的クエリ）

**Objective:** API クライアントとして、GET リクエストでユーザーをフレキシブルに検索したい。これにより、複数条件の組み合わせでフィルタリングできる。

#### Acceptance Criteria

1. When GET `/users` リクエストがクエリパラメータなしで送信される, the REST API Foundation shall 全ユーザーの一覧を HTTP 200 OK で返す。
2. When GET `/users?name=xxx` リクエストが送信される, the REST API Foundation shall `name` フィールドの部分一致（大文字小文字を区別しない）でフィルタリングした結果を返す。
3. When GET `/users?age=20` リクエストが送信される, the REST API Foundation shall `age >= 20` の条件に一致するユーザーのみを返す。
4. When GET `/users?name=xxx&age=20` のように複数パラメータが指定される, the REST API Foundation shall `BooleanBuilder` により全条件を AND 結合したクエリを実行する。
5. While 検索条件に一致するユーザーが存在しない, the REST API Foundation shall 空のリスト `[]` を HTTP 200 OK で返す。
6. The REST API Foundation shall `UserService.search()` 内で `QUser` と `BooleanBuilder` を使用し、型安全なクエリ条件を構築する。

---

### 要件 5: エラーハンドリング

**Objective:** API クライアントとして、エラー発生時に raoh の構造化エラー形式で分かりやすいレスポンスを受け取りたい。これにより、フィールドレベルのエラー詳細を確認できる。

#### Acceptance Criteria

1. If raoh の Decoder がバリデーションエラーを検出する, then the REST API Foundation shall `issues.toJsonList()` と `issues.flatten()` を使用して以下の形式でレスポンスを返す：
   ```json
   {
     "issues": [...],
     "errors": {...}
   }
   ```
2. If 存在しないエンドポイントにリクエストが送信される, then the REST API Foundation shall HTTP 404 Not Found を返す。
3. If サーバー内部エラーが発生する, then the REST API Foundation shall HTTP 500 Internal Server Error と汎用エラーメッセージを返す（スタックトレースは含めない）。
4. The REST API Foundation shall raoh の `MessageResolver.DEFAULT` を使用してエラーメッセージを解決する。
