package com.example.easyspring.domain;

import com.querydsl.core.types.Predicate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class UserRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Test
    void saveAndFindById() {
        User user = new User();
        user.setName("Bob");
        user.setEmail("bob@example.com");
        user.setAge(30);

        User saved = userRepository.save(user);

        Optional<User> found = userRepository.findById(saved.getId());
        assertThat(found).isPresent();
        assertThat(found.get().getName()).isEqualTo("Bob");
    }

    @Test
    void findAllWithPredicate() {
        User alice = new User();
        alice.setName("Alice");
        alice.setEmail("alice@example.com");
        alice.setAge(25);
        userRepository.save(alice);

        User bob = new User();
        bob.setName("Bob");
        bob.setEmail("bob@example.com");
        bob.setAge(30);
        userRepository.save(bob);

        QUser qUser = QUser.user;
        Predicate predicate = qUser.name.eq("Alice");

        Iterable<User> result = userRepository.findAll(predicate);

        assertThat(result).hasSize(1);
        assertThat(result.iterator().next().getName()).isEqualTo("Alice");
    }
}
