package com.example.easyspring.user;

import com.example.easyspring.domain.User;
import com.example.easyspring.domain.UserRepository;
import com.querydsl.core.types.Predicate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceSearchTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private UserService userService;

    private User makeUser(Long id, String name, String email, int age) {
        User u = new User();
        u.setId(id);
        u.setName(name);
        u.setEmail(email);
        u.setAge(age);
        return u;
    }

    @Test
    void searchWithNoParamsReturnsAll() {
        when(userRepository.findAll(any(Predicate.class)))
                .thenReturn(List.of(
                        makeUser(1L, "Alice", "alice@example.com", 25),
                        makeUser(2L, "Bob",   "bob@example.com",   30)
                ));

        List<UserResponse> result = userService.search(null, null, null);

        assertThat(result).hasSize(2);
    }

    @Test
    void searchWithNameOnlyFilters() {
        when(userRepository.findAll(any(Predicate.class)))
                .thenReturn(List.of(makeUser(1L, "Alice", "alice@example.com", 25)));

        List<UserResponse> result = userService.search("alice", null, null);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).name()).isEqualTo("Alice");
    }

    @Test
    void searchWithMinAgeOnly_appliesGoe() {
        when(userRepository.findAll(any(Predicate.class))).thenReturn(List.of());

        userService.search(null, 18, null);

        ArgumentCaptor<Predicate> captor = ArgumentCaptor.forClass(Predicate.class);
        verify(userRepository).findAll(captor.capture());
        assertThat(captor.getValue().toString()).contains("age >= 18");
    }

    @Test
    void searchWithMaxAgeOnly_appliesLoe() {
        when(userRepository.findAll(any(Predicate.class))).thenReturn(List.of());

        userService.search(null, null, 20);

        ArgumentCaptor<Predicate> captor = ArgumentCaptor.forClass(Predicate.class);
        verify(userRepository).findAll(captor.capture());
        assertThat(captor.getValue().toString()).contains("age <= 20");
    }

    @Test
    void searchWithBothAges_appliesRange() {
        when(userRepository.findAll(any(Predicate.class))).thenReturn(List.of());

        userService.search(null, 18, 30);

        ArgumentCaptor<Predicate> captor = ArgumentCaptor.forClass(Predicate.class);
        verify(userRepository).findAll(captor.capture());
        String predicate = captor.getValue().toString();
        assertThat(predicate).contains("age >= 18");
        assertThat(predicate).contains("age <= 30");
    }

    @Test
    void searchWithNameAndMinAge_appliesBoth() {
        when(userRepository.findAll(any(Predicate.class))).thenReturn(List.of());

        userService.search("alice", 20, null);

        ArgumentCaptor<Predicate> captor = ArgumentCaptor.forClass(Predicate.class);
        verify(userRepository).findAll(captor.capture());
        String predicate = captor.getValue().toString();
        assertThat(predicate).contains("containsIc");
        assertThat(predicate).contains("age >= 20");
    }
}
