package com.shoppingcart.user.filter;

import com.shoppingcart.user.dao.repository.UserRepository;
import com.shoppingcart.user.service.user.JwtService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class JwtFilter implements Converter<Jwt, AbstractAuthenticationToken> {
    private final UserRepository users;

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        if (jwt.getSubject() == null || jwt.getExpiresAt() == null) throw invalid();
        var user = users.findById(jwt.getSubject()).orElseThrow(JwtFilter::invalid);
        if (!user.getRol().equals(jwt.getClaim("rol"))
                || !JwtService.version(user.getPassword()).equals(jwt.getClaim("ver"))) throw invalid();
        return new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority(user.getRol())));
    }

    private static InvalidBearerTokenException invalid() {
        return new InvalidBearerTokenException("Credencial no válida.");
    }
}
