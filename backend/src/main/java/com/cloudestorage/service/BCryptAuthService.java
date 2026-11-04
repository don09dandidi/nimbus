package com.cloudestorage.service;

import com.cloudestorage.model.User;
import com.cloudestorage.repository.UserRepository;
import org.mindrot.jbcrypt.BCrypt;

import java.time.LocalDateTime;
import java.util.regex.Pattern;

public class BCryptAuthService implements AuthService {

    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[A-Za-z0-9._@-]{3,64}$");
    // hash dummy, folosit ca login-ul pe un user inexistent să consume același timp ca unul existent
    private static final String DUMMY_HASH = BCrypt.hashpw("dummy-password-for-timing", BCrypt.gensalt());

    private final UserRepository userRepository;
    private final PasswordPolicy passwordPolicy;

    public BCryptAuthService(UserRepository userRepository, PasswordPolicy passwordPolicy) {
        this.userRepository = userRepository;
        this.passwordPolicy = passwordPolicy;
    }

    @Override
    public User register(String username, String plainPassword) {
        if (username == null || !USERNAME_PATTERN.matcher(username).matches()) {
            throw new InvalidInputException("Username invalid (3–64 caractere: litere, cifre, . _ @ -)");
        }
        passwordPolicy.validate(username, plainPassword);

        if (userRepository.findByUsername(username) != null) {
            throw new ApiException(409, "Username-ul este deja folosit");
        }

        String hashedPassword = BCrypt.hashpw(plainPassword, BCrypt.gensalt());
        User newUser = new User(null, username, hashedPassword, null, false, LocalDateTime.now());

        return userRepository.save(newUser);
    }

    @Override
    public User login(String username, String plainPassword) {
        if (username == null || plainPassword == null) {
            throw new ApiException(401, "Username sau parolă incorecte");
        }

        User user = userRepository.findByUsername(username);

        if (user == null) {
            // verificare dummy: răspunsul durează cât pentru un user real (fără enumerare prin timing)
            BCrypt.checkpw(plainPassword, DUMMY_HASH);
            throw new ApiException(401, "Username sau parolă incorecte");
        }
        if (!user.checkPassword(plainPassword)) {
            throw new ApiException(401, "Username sau parolă incorecte");
        }

        return user;
    }

    @Override
    public User changePassword(User user, String newPlainPassword) {
        passwordPolicy.validate(user.getUsername(), newPlainPassword);

        String newHashedPassword = BCrypt.hashpw(newPlainPassword, BCrypt.gensalt());

        User updatedUser = new User(
                user.getId(), user.getUsername(), newHashedPassword,
                user.getTwoFactorSecret(), user.isTwoFactorEnabled(), user.getCreatedAt()
        );

        return userRepository.update(updatedUser);
    }
}
