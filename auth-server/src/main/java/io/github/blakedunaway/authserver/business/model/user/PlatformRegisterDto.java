package io.github.blakedunaway.authserver.business.model.user;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class PlatformRegisterDto {

    private String email;

    @JsonIgnore
    private String password;
}
