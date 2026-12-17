package io.github.blakedunaway.authserver.business.model.user;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class PlatformRegisterDto {

    @NotBlank(message = "Enter your first name.")
    @Size(max = 100, message = "First name must be 100 characters or fewer.")
    private String firstName;

    @NotBlank(message = "Enter your last name.")
    @Size(max = 100, message = "Last name must be 100 characters or fewer.")
    private String lastName;

    private String email;

    @JsonIgnore
    private String password;

}
