# curl コマンド集

## POST /users - ユーザー登録

### 正常登録: Alice (25歳)
```sh
curl -s -X POST http://localhost:8080/users \
  -H "Content-Type: application/json" \
  -d '{"name": "Alice", "email": "alice@example.com", "age": 25}'
```

### 正常登録: Bob (30歳)
```sh
curl -s -X POST http://localhost:8080/users \
  -H "Content-Type: application/json" \
  -d '{"name": "Bob", "email": "bob@example.com", "age": 30}'
```

### 正常登録: Carol (17歳)
```sh
curl -s -X POST http://localhost:8080/users \
  -H "Content-Type: application/json" \
  -d '{"name": "Carol", "email": "carol@example.com", "age": 17}'
```

### バリデーションエラー: name 欠損
```sh
curl -s -X POST http://localhost:8080/users \
  -H "Content-Type: application/json" \
  -d '{"email": "noname@example.com", "age": 20}'
```

### バリデーションエラー: email 不正フォーマット
```sh
curl -s -X POST http://localhost:8080/users \
  -H "Content-Type: application/json" \
  -d '{"name": "Dave", "email": "not-an-email", "age": 20}'
```

### バリデーションエラー: age が範囲外 (負の値)
```sh
curl -s -X POST http://localhost:8080/users \
  -H "Content-Type: application/json" \
  -d '{"name": "Eve", "email": "eve@example.com", "age": -1}'
```

### バリデーションエラー: age が範囲外 (151以上)
```sh
curl -s -X POST http://localhost:8080/users \
  -H "Content-Type: application/json" \
  -d '{"name": "Frank", "email": "frank@example.com", "age": 200}'
```

### バリデーションエラー: 複数フィールド欠損
```sh
curl -s -X POST http://localhost:8080/users \
  -H "Content-Type: application/json" \
  -d '{"age": 25}'
```

---

## GET /users - ユーザー検索

### 全件取得 (パラメータなし)
```sh
curl -s http://localhost:8080/users
```

### name 部分一致: "alice"
```sh
curl -s "http://localhost:8080/users?name=alice"
```

### minAge のみ: 18歳以上
```sh
curl -s "http://localhost:8080/users?minAge=18"
```

### maxAge のみ: 20歳以下
```sh
curl -s "http://localhost:8080/users?maxAge=20"
```

### 年齢範囲: 18歳以上30歳以下
```sh
curl -s "http://localhost:8080/users?minAge=18&maxAge=30"
```

### name + 年齢範囲 AND 検索
```sh
curl -s "http://localhost:8080/users?name=alice&minAge=18&maxAge=30"
```

### マッチなし (空リスト)
```sh
curl -s "http://localhost:8080/users?name=zzznomatch"
```

---

## H2 Console

ブラウザで確認できるよ！

- URL: http://localhost:8080/h2-console
- JDBC URL: `jdbc:h2:mem:testdb`
- User Name: `sa`
- Password: (空)
