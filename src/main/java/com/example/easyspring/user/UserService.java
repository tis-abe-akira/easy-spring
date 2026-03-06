package com.example.easyspring.user;

import com.example.easyspring.domain.QUser;
import com.example.easyspring.domain.User;
import com.example.easyspring.domain.UserRepository;
import com.example.easyspring.openapi.UserRegisterRequest;
import com.querydsl.core.BooleanBuilder;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional
    public UserResponse register(UserRegisterRequest request) {
        User user = new User();
        user.setName(request.getName());
        user.setEmail(request.getEmail());
        user.setAge(request.getAge());

        User saved = userRepository.save(user);

        return toResponse(saved);
    }

    public List<UserResponse> search(String name, Integer minAge, Integer maxAge) {
        QUser qUser = QUser.user;
        BooleanBuilder builder = new BooleanBuilder();

        if (name != null) {
            builder.and(qUser.name.containsIgnoreCase(name));
        }
        if (minAge != null) {
            builder.and(qUser.age.goe(minAge));
        }
        if (maxAge != null) {
            builder.and(qUser.age.loe(maxAge));
        }

        List<UserResponse> result = new ArrayList<>();
        for (User user : userRepository.findAll(builder)) {
            result.add(toResponse(user));
        }
        return result;
    }

    private UserResponse toResponse(User user) {
        return new UserResponse(user.getId(), user.getName(), user.getEmail(), user.getAge());
    }
}
