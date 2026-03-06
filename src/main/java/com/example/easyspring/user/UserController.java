package com.example.easyspring.user;

import com.fasterxml.jackson.databind.JsonNode;
import net.unit8.raoh.Decoder;
import net.unit8.raoh.Err;
import net.unit8.raoh.Issues;
import net.unit8.raoh.MessageResolver;
import net.unit8.raoh.Ok;
import net.unit8.raoh.Path;
import net.unit8.raoh.Result;
import net.unit8.raoh.json.JsonDecoder;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static net.unit8.raoh.json.JsonDecoders.*;

@RestController
@RequestMapping("/users")
public class UserController {

    record Name(String value) {}
    record Email(String value) {}
    record Age(int value) {}

    record RegisterUserCommand(Name name, Email email, Age age) {
        static Result<RegisterUserCommand> parse(Name name, Email email, Age age) {
            return Result.ok(new RegisterUserCommand(name, email, age));
        }
    }

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    private static JsonDecoder<Name> name() {
        Decoder<JsonNode, Name> dec = string().trim().nonBlank().map(Name::new);
        return dec::decode;
    }

    private static JsonDecoder<Email> email() {
        Decoder<JsonNode, Email> dec = string().trim().email().map(Email::new);
        return dec::decode;
    }

    private static JsonDecoder<Age> age() {
        Decoder<JsonNode, Age> dec = int_().range(0, 150).map(Age::new);
        return dec::decode;
    }

    private static JsonDecoder<RegisterUserCommand> command() {
        Decoder<JsonNode, RegisterUserCommand> dec = combine(
                field("name",  name()),
                field("email", email()),
                field("age",   age())
        ).flatMap(RegisterUserCommand::parse);
        return dec::decode;
    }

    @PostMapping
    public ResponseEntity<?> register(@RequestBody JsonNode body) {
        return switch (command().decode(body, Path.ROOT)) {
            case Ok<RegisterUserCommand>(var cmd) ->
                    ResponseEntity.status(HttpStatus.CREATED).body(userService.register(cmd));
            case Err<RegisterUserCommand>(var issues) ->
                    ResponseEntity.badRequest().body(errorBody(issues.resolve(MessageResolver.DEFAULT)));
        };
    }

    @GetMapping
    public List<UserResponse> search(
            @RequestParam(required = false) String name,
            @RequestParam(required = false) Integer minAge,
            @RequestParam(required = false) Integer maxAge) {
        return userService.search(name, minAge, maxAge);
    }

    private static Map<String, Object> errorBody(Issues issues) {
        var body = new LinkedHashMap<String, Object>();
        body.put("issues", issues.toJsonList());
        body.put("errors", issues.flatten());
        return body;
    }
}
