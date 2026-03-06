# easy-spring

Spring Boot + [raoh](https://github.com/kawasima/raoh) + Querydsl を組み合わせた REST API のデモプロジェクト。

**コンセプト: ドメインロジックに集中し、IO 周りの定型コードを省力化する。**

- **raoh** がリクエストのパース・バリデーションを宣言的に処理
- **Querydsl** が動的クエリの条件組み立てを型安全に処理
- どちらも「ボイラープレートを書かずにドメインの意図を表現する」方向を向いている

---

## 技術スタック

| 項目 | 内容 |
|---|---|
| Spring Boot | 3.5.7 |
| Java | 25 |
| raoh | 0.1.0 ([Maven Central](https://repo1.maven.org/maven2/net/unit8/raoh/raoh/0.1.0/)) |
| Querydsl | 5.1.0 (jakarta) |
| DB | H2 インメモリ |

---

## raoh によるパース & バリデーション

Spring の `@Valid` / `@Validated` を使わず、raoh の `Decoder` にバリデーション責務を集約する。

```java
// コントローラー内に value object を inner record として定義
record Name(String value) {}
record Email(String value) {}
record Age(int value) {}

// 各フィールドのデコーダを宣言的に組み立てる
private static JsonDecoder<Name> name() {
    Decoder<JsonNode, Name> dec = string().trim().nonBlank().map(Name::new);
    return dec::decode;
}
private static JsonDecoder<Age> age() {
    Decoder<JsonNode, Age> dec = int_().range(0, 150).map(Age::new);
    return dec::decode;
}

// combine で複合デコーダを構築し、cross-field バリデーションは flatMap で拡張できる
private static JsonDecoder<RegisterUserCommand> command() {
    Decoder<JsonNode, RegisterUserCommand> dec = combine(
            field("name",  name()),
            field("email", email()),
            field("age",   age())
    ).flatMap(RegisterUserCommand::parse);
    return dec::decode;
}
```

デコード結果は `Result<T>` (sealed: `Ok<T>` / `Err<T>`) で返るため、Java 25 のパターンマッチで分岐できる。

```java
return switch (command().decode(body, Path.ROOT)) {
    case Ok<RegisterUserCommand>(var cmd) ->
            ResponseEntity.status(HttpStatus.CREATED).body(userService.register(cmd));
    case Err<RegisterUserCommand>(var issues) ->
            ResponseEntity.badRequest().body(errorBody(issues.resolve(MessageResolver.DEFAULT)));
};
```

バリデーションエラー時は `issues`（フィールド別エラー一覧）と `errors`（フラット MAP）を返す。

```json
{
  "issues": [{"path": "/age", "message": "must be between 0 and 150"}],
  "errors": {"/age": "must be between 0 and 150"}
}
```

---

## Querydsl による動的検索

`BooleanBuilder` でクエリ条件を動的に組み立てる。null チェックだけで between / goe / loe を自然に表現できる。

```java
QUser qUser = QUser.user;
BooleanBuilder builder = new BooleanBuilder();
if (name   != null) builder.and(qUser.name.containsIgnoreCase(name));
if (minAge != null) builder.and(qUser.age.goe(minAge));
if (maxAge != null) builder.and(qUser.age.loe(maxAge));
return userRepository.findAll(builder);
```

`UserRepository` は `QuerydslPredicateExecutor<User>` を継承するだけで `findAll(Predicate)` が使えるようになる。

---

## エンドポイント

### POST /users — ユーザー登録

```sh
curl -s -X POST http://localhost:8080/users \
  -H "Content-Type: application/json" \
  -d '{"name": "Alice", "email": "alice@example.com", "age": 25}'
```

### GET /users — ユーザー検索

```sh
# 全件
curl -s http://localhost:8080/users

# name 部分一致
curl -s "http://localhost:8080/users?name=alice"

# 年齢範囲 (minAge / maxAge は任意組み合わせ)
curl -s "http://localhost:8080/users?minAge=18&maxAge=30"
```

その他の curl コマンド例は [curl-commands.md](./curl-commands.md) を参照。

---

## 起動方法

```sh
JAVA_HOME=~/.asdf/installs/java/adoptopenjdk-25.0.2+10.0.LTS mvn spring-boot:run
```

起動後、H2 コンソールで DB の中身を確認できる。

- URL: http://localhost:8080/h2-console
- JDBC URL: `jdbc:h2:mem:testdb`
- User Name: `sa` / Password: (空)

---

## テスト実行

```sh
JAVA_HOME=~/.asdf/installs/java/adoptopenjdk-25.0.2+10.0.LTS mvn test
```

32 tests — unit / slice (`@WebMvcTest`, `@DataJpaTest`) / integration (`@SpringBootTest`) を網羅。
