package com.shoppingcart.user.service.user.impl;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import static com.shoppingcart.user.util.AppUtil.validPassword;
import java.util.List;
import java.util.Locale;
import com.shoppingcart.user.dao.entity.UserEntity;
import com.shoppingcart.user.dao.repository.UserRepository;
import com.shoppingcart.user.dto.*;
import com.shoppingcart.user.service.user.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class UserJpaService implements UserService {
    private final PasswordEncoder passwordEncoder;
    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;

    @Override
    public JwtResponse login(LoginRequest input) {
        if (input == null || input.getPassword().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException();
        }
        String email = input.getUser().strip().toLowerCase(Locale.ROOT);
        var auth = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(email, input.getPassword()));
        var account = (JpaUserDetailService.Account) auth.getPrincipal();
        return new JwtResponse(jwtService.issue(account.getUsername(), account.role, account.version));
    }

    @Override
    public JwtResponse signUp(SignUpRequest input) {
        if (input == null || !validPassword(input.getPassword())) throw new IllegalArgumentException();
        var user = new UserEntity();
        user.setName(input.getName().strip());
        user.setEmail(input.getEmail().strip().toLowerCase(Locale.ROOT));
        user.setAddress(input.getAddress().strip());
        user.setPhoneNumber(input.getPhoneNumber().strip());
        user.setPassword(passwordEncoder.encode(input.getPassword()));
        user.setCreatedAt(new Date());
        user.setRol("GUEST");
        userRepository.saveAndFlush(user);
        return new JwtResponse(jwtService.issue(user.getEmail(), user.getRol(), JwtService.version(user.getPassword())));
    }

    @Override
    public List<UserResponse> getAllUsers() {
        return userRepository.findAll().stream()
                .map(user -> new UserResponse().email(user.getEmail()).name(user.getName())).toList();
    }
}
