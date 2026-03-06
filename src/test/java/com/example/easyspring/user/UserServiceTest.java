package com.example.easyspring.user;

import com.example.easyspring.domain.User;
import com.example.easyspring.domain.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private UserService userService;

    @Test
    void registerSavesUserAndReturnsResponse() {
        User savedUser = new User();
        savedUser.setId(1L);
        savedUser.setName("Alice");
        savedUser.setEmail("alice@example.com");
        savedUser.setAge(25);
        when(userRepository.save(any(User.class))).thenReturn(savedUser);

        var command = new UserController.RegisterUserCommand(
                new UserController.Name("Alice"),
                new UserController.Email("alice@example.com"),
                new UserController.Age(25)
        );

        UserResponse response = userService.register(command);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.name()).isEqualTo("Alice");
        assertThat(response.email()).isEqualTo("alice@example.com");
        assertThat(response.age()).isEqualTo(25);
        verify(userRepository).save(any(User.class));
    }
}
