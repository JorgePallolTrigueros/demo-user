package com.shoppingcart.user.service.user;

import com.shoppingcart.user.dao.repository.UserRepository;
import com.shoppingcart.user.dao.entity.UserEntity;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.*;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class JpaUserDetailService implements UserDetailsService {
    private final UserRepository users;

    public static final class Account extends User {
        public final String role;
        public final String version;

        public Account(UserEntity user) {
            super(user.getEmail(), user.getPassword(), List.of(new SimpleGrantedAuthority(user.getRol())));
            role = user.getRol();
            version = JwtService.version(user.getPassword());
        }
    }

    @Override
    public Account loadUserByUsername(String email) {
        return users.findById(email).map(Account::new)
                .orElseThrow(() -> new UsernameNotFoundException("Credenciales incorrectas."));
    }
}
