package com.shoppingcart.user.dao.entity;

import java.util.Date;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.domain.Persistable;

@Getter
@Setter
@Entity
@Table(name = "`user`")
public class UserEntity implements Persistable<String> {
    @Id private String email;
    private String name;
    private String phoneNumber;
    private String address;
    private String password;
    private String rol;
    private Date createdAt;

    // Un correo asignado por el cliente debe crear una fila, nunca actualizar otra.
    @Transient private boolean fresh = true;
    @Override public String getId() { return email; }
    @Override public boolean isNew() { return fresh; }

    @PostLoad @PostPersist
    void persisted() { fresh = false; }
}
