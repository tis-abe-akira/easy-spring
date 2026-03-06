# Implementation Plan

- [ ] 1. Maven プロジェクトと開発環境のセットアップ

- [x] 1.1 Spring Boot 3.5.7 と Querydsl を pom.xml に設定する
  - Spring Boot parent 3.5.7 を設定し、`<java.version>25</java.version>` を properties に追加する
  - `spring-boot-starter-web`、`spring-boot-starter-data-jpa`、`h2`（runtime スコープ）を依存関係に追加する
  - `querydsl-jpa:5.1.0` を `<classifier>jakarta</classifier>` 付きで依存関係に追加する
  - `maven-compiler-plugin` の `annotationProcessorPaths` に `querydsl-apt:5.1.0:jakarta` と `jakarta.persistence-api` を追加して Q クラス自動生成を有効化する
  - `mvn compile` を実行して設定が正しく動作することを確認する
  - _Requirements: 1.1, 1.2, 1.4, 1.7_

- [x] 1.2 raoh を pom.xml に依存関係として追加する（Maven Central 公開済み）
  - `net.unit8.raoh:raoh:0.1.0` が Maven Central に公開済みのため、ローカルビルド不要
  - プロジェクトの pom.xml に `net.unit8.raoh:raoh:0.1.0` を依存関係として追加する
  - `mvn compile` で raoh クラスが Maven Central から解決できることを確認する
  - _Requirements: 1.5_

- [x] 1.3 H2 インメモリ DB と JPA の設定を追加する
  - `application.properties` に H2 インメモリ接続設定（`spring.datasource.url=jdbc:h2:mem:testdb`）を追加する
  - `spring.h2.console.enabled=true` と `spring.h2.console.path=/h2-console` を設定する
  - `spring.jpa.hibernate.ddl-auto=create-drop` を設定してアプリ起動時にスキーマを自動生成する
  - アプリケーションを起動して `http://localhost:8080/h2-console` へアクセスできることを確認する
  - _Requirements: 1.3, 1.6_

- [ ] 2. ユーザードメイン層の実装

- [x] 2.1 User JPA エンティティを定義する
  - `@Entity @Table(name = "users")` アノテーションを付けた User クラスを作成する
  - `id`（Long 型、`@GeneratedValue` 自動採番）、`name`（String、NOT NULL）、`age`（int）、`email`（String、NOT NULL）フィールドを追加する
  - `mvn compile` で `QUser` クラスが `target/generated-sources/annotations` に生成されることを確認する
  - _Requirements: 2.1_

- [x] 2.2 UserRepository に Querydsl 対応の継承を追加する
  - `JpaRepository<User, Long>` と `QuerydslPredicateExecutor<User>` を継承した `UserRepository` インターフェースを作成する
  - 追加メソッドは一切不要で、継承のみで `findAll(Predicate)`・`save()`・`findById()` が利用可能になることを確認する
  - _Requirements: 2.2, 2.3, 2.4_

- [ ] 3. ユーザー登録機能の実装（raoh Decoder パターン）

- [x] 3.1 UserController 内に value object record と raoh Decoder を定義する
  - `UserController` 内に `Name(String value)`、`Email(String value)`、`Age(int value)` の inner record を定義する
  - `RegisterUserCommand(Name name, Email email, Age age)` を inner record として定義し、`parse()` static メソッドで cross-field バリデーションの拡張ポイントを設ける
  - 各フィールドに対応するプライベート static デコーダメソッド `name()`、`email()`、`age()` を定義する
  - `command()` メソッドを `combine(...).flatMap(RegisterUserCommand::parse)` で定義する
  - Spring の `@Valid` / `@Validated` は使用せず、raoh Decoder にバリデーション責務を完全に委ねる
  - _Requirements: 3.1, 3.2, 3.5, 3.6, 3.7_

- [x] 3.2 UserService にユーザー登録ロジックを実装する
  - `@Service` を付けたコンストラクタインジェクションの `UserService` クラスを作成する
  - `register(UserController.RegisterUserCommand command)` メソッドを実装し、value object から `User` エンティティを生成（`command.name().value()` 等）して `UserRepository.save()` で永続化する
  - 保存後の User 情報（id 含む）を `UserResponse` レコードに変換して返す
  - メソッドに `@Transactional` を付けてトランザクション境界を設定する
  - _Requirements: 3.3_

- [x] 3.3 POST /users エンドポイントで登録処理とエラーレスポンスを実装する（3.1 と同時実装済み）
  - `@RestController @RequestMapping("/users")` を付けた `UserController` クラスを作成する
  - `@PostMapping` メソッドで `@RequestBody JsonNode body` を受け取り、`command().decode(body, Path.ROOT)` を呼び出す
  - `switch` 式でパターンマッチング: `case Ok<RegisterUserCommand>(var cmd) ->` の場合は `UserService.register(cmd)` を呼び出し HTTP 201 で `UserResponse` を返す
  - `case Err<RegisterUserCommand>(var issues) ->` の場合は `issues.resolve(MessageResolver.DEFAULT)` でメッセージを解決し、`issues.toJsonList()` と `issues.flatten()` を使って `{"issues": [...], "errors": {...}}` の形式で HTTP 400 を返す
  - _Requirements: 3.1, 3.3, 3.4, 3.7, 5.1_

- [ ] 4. ユーザー検索機能の実装（Querydsl 動的クエリ）

- [x] 4.1 UserService に動的検索ロジックを実装する
  - `UserService` に `search(String name, Integer minAge, Integer maxAge)` メソッドを追加する
  - `QUser user = QUser.user` と `BooleanBuilder builder = new BooleanBuilder()` で検索条件の器を作る
  - `name != null` の場合は `builder.and(user.name.containsIgnoreCase(name))` で部分一致条件を追加する
  - `minAge != null` の場合は `builder.and(user.age.goe(minAge))` で minAge 以上の条件を追加する
  - `maxAge != null` の場合は `builder.and(user.age.loe(maxAge))` で maxAge 以下の条件を追加する
  - 両方指定で between 相当、片方のみでも自然に動作する（minAge のみ→以上、maxAge のみ→以下）
  - `userRepository.findAll(builder)` を呼び出して結果を `List<UserResponse>` に変換して返す
  - _Requirements: 4.1, 4.2, 4.3, 4.4, 4.5, 4.6_

- [x] 4.2 GET /users エンドポイントでクエリパラメータ検索を実装する
  - `UserController` に `@GetMapping` メソッドを追加し、`@RequestParam(required = false) String name`、`@RequestParam(required = false) Integer minAge`、`@RequestParam(required = false) Integer maxAge` を受け取る
  - `UserService.search(name, minAge, maxAge)` に委譲して結果を HTTP 200 で返す
  - パラメータなしの場合は全件返却、`?minAge=18` のみで 18 歳以上、`?maxAge=20` のみで 20 歳以下、両方指定で範囲絞り込み
  - _Requirements: 4.1, 4.2, 4.3, 4.4, 4.5_

- [x] 5. (P) グローバル例外ハンドラの実装
  - `@ControllerAdvice` を付けた `GlobalExceptionHandler` クラスを新規ファイルとして作成する
  - `@ExceptionHandler(Exception.class)` メソッドで未捕捉の汎用例外を捕捉する
  - スタックトレースを含めず、汎用エラーメッセージのみを HTTP 500 で返す
  - Task 3・Task 4 とは独立したファイルのため並列実装が可能（Task 1 完了後から着手できる）
  - _Requirements: 5.2, 5.3, 5.4_

- [ ] 6. 統合テストとエンドツーエンド動作確認

- [x] 6.1 ユーザー登録エンドポイントの統合テストを実装する
  - `@SpringBootTest` + `@AutoConfigureMockMvc` を使った統合テストクラスを作成する
  - 有効なリクエストボディ（name, email, age 全て有効）で POST `/users` を呼び出し、HTTP 201 と `UserResponse`（id 含む）が返ることを検証する
  - `name` 欠損のリクエストで POST `/users` を呼び出し、HTTP 400 と `issues` フィールドを含むレスポンスが返ることを検証する
  - `age` が範囲外（-1 や 200）のリクエストで HTTP 400 が返ることを検証する
  - _Requirements: 3.3, 3.4, 3.5, 3.6, 5.1_

- [x] 6.2 ユーザー検索エンドポイントの統合テストを実装する
  - テストデータを事前に登録してから検索テストを実行する
  - パラメータなしの GET `/users` で全件返却（HTTP 200）を検証する
  - `?name=alice` で部分一致フィルタリング結果を検証する
  - `?age=20` で age >= 20 のフィルタリング結果を検証する
  - `?name=alice&age=20` で AND 結合クエリ結果を検証する
  - 条件に一致するユーザーが存在しない場合に空リスト `[]` で HTTP 200 が返ることを検証する
  - _Requirements: 4.1, 4.2, 4.3, 4.4, 4.5_

- [x]* 6.3 UserService の単体テストを実装する
  - `UserRepository` をモック化して `UserService.register()` の動作を検証する
  - `BooleanBuilder` の条件構築を検証: name のみ・age のみ・両方・両方 null の 4 パターンをテストする
  - _Requirements: 3.3, 4.6_
