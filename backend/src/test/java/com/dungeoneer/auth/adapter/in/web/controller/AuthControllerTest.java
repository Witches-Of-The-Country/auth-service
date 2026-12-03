package com.dungeoneer.auth.adapter.in.web.controller;

import com.dungeoneer.auth.application.dto.AuthResponseDto;
import com.dungeoneer.auth.application.dto.UserProfileDto;
import com.dungeoneer.auth.application.port.in.GetProfileUseCase;
import com.dungeoneer.auth.application.port.in.LoginUserCommand;
import com.dungeoneer.auth.application.port.in.LoginUserUseCase;
import com.dungeoneer.auth.application.port.in.RegisterUserCommand;
import com.dungeoneer.auth.application.port.in.RegisterUserUseCase;
import com.dungeoneer.auth.core.web.GlobalExceptionHandler;
import com.dungeoneer.auth.domain.exception.DuplicateUserException;
import com.dungeoneer.auth.domain.exception.InvalidCredentialsException;
import com.dungeoneer.auth.domain.model.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private RegisterUserUseCase registerUserUseCase;

    @Mock
    private LoginUserUseCase loginUserUseCase;

    @Mock
    private GetProfileUseCase getProfileUseCase;

    @Mock
    private com.dungeoneer.auth.application.port.in.UpdateUserRolesUseCase updateUserRolesUseCase;

    @Mock
    private com.dungeoneer.auth.application.port.in.SelfPromoteUseCase selfPromoteUseCase;

    @Mock
    private com.dungeoneer.auth.application.port.out.TokenProviderPort tokenProviderPort;

    @Mock
    private com.dungeoneer.auth.application.port.in.UpdateAvatarUseCase updateAvatarUseCase;

    @Mock
    private com.dungeoneer.auth.application.port.out.PasswordCipherPort passwordCipherPort;

    private AuthController authController;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        authController = new AuthController(
                registerUserUseCase,
                loginUserUseCase,
                getProfileUseCase,
                updateUserRolesUseCase,
                selfPromoteUseCase,
                updateAvatarUseCase,
                tokenProviderPort,
                passwordCipherPort,
                false
        );
        mockMvc = MockMvcBuilders.standaloneSetup(authController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("POST /api/auth/register with valid payload returns 201 Created and JWT")
    void shouldRegisterSuccessfully() throws Exception {
        String jsonPayload = """
                {
                    "email": "aragorn@gondor.com",
                    "nickname": "Strider",
                    "birthdate": "1987-03-01",
                    "password": "kingofgondor123"
                }
                """;

        AuthResponseDto responseDto = AuthResponseDto.bearer(
                "fake.jwt.token",
                86400L,
                new UserProfileDto(UUID.randomUUID(), "aragorn@gondor.com", "Strider", LocalDate.of(1987, 3, 1), List.of(Role.PLAYER))
        );

        when(registerUserUseCase.register(any(RegisterUserCommand.class))).thenReturn(responseDto);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonPayload))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Set-Cookie"))
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("dungeoneer_auth_token=fake.jwt.token")))
                .andExpect(jsonPath("$.accessToken").value("fake.jwt.token"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.email").value("aragorn@gondor.com"))
                .andExpect(jsonPath("$.user.nickname").value("Strider"));
    }

    @Test
    @DisplayName("POST /api/auth/register with RSA-2048 encrypted password (>340 chars) passes @Size validation and returns 201 Created")
    void shouldAcceptRsaEncryptedPasswordOnRegister() throws Exception {
        String rsaPayload = "rsa:" + "A".repeat(344);
        String jsonPayload = String.format("""
                {
                    "email": "aragorn@gondor.com",
                    "nickname": "Strider",
                    "birthdate": "1987-03-01",
                    "password": "%s"
                }
                """, rsaPayload);

        AuthResponseDto responseDto = AuthResponseDto.bearer(
                "fake.jwt.token",
                86400L,
                new UserProfileDto(UUID.randomUUID(), "aragorn@gondor.com", "Strider", LocalDate.of(1987, 3, 1), List.of(Role.PLAYER))
        );

        when(registerUserUseCase.register(any(RegisterUserCommand.class))).thenReturn(responseDto);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").value("fake.jwt.token"));
    }

    @Test
    @DisplayName("POST /api/auth/register with duplicate email returns 409 Conflict ProblemDetail")
    void shouldReturn409OnDuplicateEmail() throws Exception {
        String jsonPayload = """
                {
                    "email": "aragorn@gondor.com",
                    "nickname": "Strider",
                    "birthdate": "1987-03-01",
                    "password": "kingofgondor123"
                }
                """;

        when(registerUserUseCase.register(any(RegisterUserCommand.class)))
                .thenThrow(new DuplicateUserException("Email is already registered: aragorn@gondor.com"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonPayload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    @DisplayName("POST /api/auth/register with invalid DTO returns 422 Unprocessable Entity")
    void shouldReturn422OnInvalidDto() throws Exception {
        String jsonPayload = """
                {
                    "email": "invalid-email",
                    "nickname": "ab",
                    "birthdate": "2099-01-01",
                    "password": "short"
                }
                """;

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonPayload))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.title").value("Validation Error"))
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.nickname").exists())
                .andExpect(jsonPath("$.errors.birthdate").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    @DisplayName("POST /api/auth/login with valid credentials returns 200 OK and JWT")
    void shouldLoginSuccessfully() throws Exception {
        String jsonPayload = """
                {
                    "email": "aragorn@gondor.com",
                    "password": "kingofgondor123"
                }
                """;

        AuthResponseDto responseDto = AuthResponseDto.bearer(
                "valid.jwt.token",
                86400L,
                new UserProfileDto(UUID.randomUUID(), "aragorn@gondor.com", "Strider", LocalDate.of(1987, 3, 1), List.of(Role.PLAYER))
        );

        when(loginUserUseCase.login(any(LoginUserCommand.class))).thenReturn(responseDto);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("valid.jwt.token"))
                .andExpect(jsonPath("$.user.nickname").value("Strider"));
    }

    @Test
    @DisplayName("POST /api/auth/login with invalid credentials returns 401 Unauthorized ProblemDetail")
    void shouldReturn401OnBadCredentials() throws Exception {
        String jsonPayload = """
                {
                    "email": "aragorn@gondor.com",
                    "password": "wrongpassword"
                }
                """;

        when(loginUserUseCase.login(any(LoginUserCommand.class)))
                .thenThrow(new InvalidCredentialsException("Invalid email or password"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonPayload))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    @DisplayName("GET /api/auth/me with valid Bearer token returns 200 and UserProfileDto")
    void shouldReturnProfileWithValidToken() throws Exception {
        UUID userId = UUID.randomUUID();
        UserProfileDto profile = new UserProfileDto(userId, "aragorn@gondor.com", "Strider", LocalDate.of(1990, 1, 1), List.of(Role.PLAYER));

        when(getProfileUseCase.getProfileFromToken("valid.jwt.token")).thenReturn(Optional.of(profile));

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer valid.jwt.token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(userId.toString()))
                .andExpect(jsonPath("$.email").value("aragorn@gondor.com"))
                .andExpect(jsonPath("$.nickname").value("Strider"));
    }

    @Test
    @DisplayName("GET /api/auth/me without token returns 401 Unauthorized")
    void shouldReturn401WithoutAuthorizationHeader() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("GET /api/auth/me with invalid or wiped token returns 401 Unauthorized")
    void shouldReturn401WhenUserNotFound() throws Exception {
        when(getProfileUseCase.getProfileFromToken("wiped.jwt.token")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer wiped.jwt.token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("POST /api/auth/users/{userId}/roles with matching caller returns 200 OK")
    void shouldAddRoleSuccessfully() throws Exception {
        UUID userId = UUID.randomUUID();
        UserProfileDto profile = new UserProfileDto(userId, "aragorn@gondor.com", "Strider", LocalDate.of(1990, 1, 1), List.of(Role.PLAYER, Role.DUNGEON_MASTER));
        AuthResponseDto authResponse = AuthResponseDto.bearer("new.jwt.token", 86400L, profile);

        when(updateUserRolesUseCase.addRole(eq(userId), eq(Role.DUNGEON_MASTER))).thenReturn(authResponse);

        mockMvc.perform(post("/api/auth/users/" + userId + "/roles")
                        .header("X-User-Id", userId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\": \"DUNGEON_MASTER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("new.jwt.token"))
                .andExpect(jsonPath("$.user.roles[1]").value("DUNGEON_MASTER"));
    }

    @Test
    @DisplayName("POST /api/auth/users/{userId}/roles without auth returns 401 Unauthorized (SEC-CRIT-01)")
    void shouldReturn401WhenAddingRoleWithoutAuth() throws Exception {
        UUID userId = UUID.randomUUID();

        mockMvc.perform(post("/api/auth/users/" + userId + "/roles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\": \"DUNGEON_MASTER\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("POST /api/auth/users/{userId}/roles with mismatched caller returns 403 Forbidden (SEC-CRIT-01)")
    void shouldReturn403WhenAddingRoleForOtherUser() throws Exception {
        UUID targetUserId = UUID.randomUUID();
        UUID attackerUserId = UUID.randomUUID();

        mockMvc.perform(post("/api/auth/users/" + targetUserId + "/roles")
                        .header("X-User-Id", attackerUserId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\": \"DUNGEON_MASTER\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("POST /api/auth/users/{userId}/roles with missing role returns 422 Unprocessable Entity")
    void shouldFailValidationOnMissingRole() throws Exception {
        UUID userId = UUID.randomUUID();

        mockMvc.perform(post("/api/auth/users/" + userId + "/roles")
                        .header("X-User-Id", userId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    @DisplayName("POST /api/auth/me/roles/promote-dm with valid token returns 200 and updated JWT")
    void shouldSelfPromoteToDmSuccessfully() throws Exception {
        UUID userId = UUID.randomUUID();
        UserProfileDto profile = new UserProfileDto(userId, "aragorn@gondor.com", "Strider", LocalDate.of(1990, 1, 1), List.of(Role.PLAYER, Role.DUNGEON_MASTER));
        AuthResponseDto authResponse = AuthResponseDto.bearer("promoted.jwt.token", 86400L, profile);

        when(tokenProviderPort.validateTokenAndGetUserId("valid.bearer.token")).thenReturn(Optional.of(userId));
        when(selfPromoteUseCase.promoteToDungeonMaster(userId)).thenReturn(authResponse);

        mockMvc.perform(post("/api/auth/me/roles/promote-dm")
                        .header("Authorization", "Bearer valid.bearer.token"))
                .andExpect(status().isOk())
                .andExpect(header().exists("Set-Cookie"))
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("dungeoneer_auth_token=promoted.jwt.token")))
                .andExpect(jsonPath("$.accessToken").value("promoted.jwt.token"))
                .andExpect(jsonPath("$.user.roles[1]").value("DUNGEON_MASTER"));
    }

    @Test
    @DisplayName("POST /api/auth/me/roles/promote-dm without token returns 401 Unauthorized")
    void shouldReturn401WhenPromotingWithoutToken() throws Exception {
        mockMvc.perform(post("/api/auth/me/roles/promote-dm"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("POST /api/auth/me/roles/toggle-dm with valid token returns 200 and updated JWT")
    void shouldToggleDmRoleSuccessfully() throws Exception {
        UUID userId = UUID.randomUUID();
        UserProfileDto profile = new UserProfileDto(userId, "aragorn@gondor.com", "Strider", LocalDate.of(1990, 1, 1), List.of(Role.PLAYER));
        AuthResponseDto authResponse = AuthResponseDto.bearer("demoted.jwt.token", 86400L, profile);

        when(tokenProviderPort.validateTokenAndGetUserId("valid.bearer.token")).thenReturn(Optional.of(userId));
        when(selfPromoteUseCase.toggleDungeonMasterRole(userId)).thenReturn(authResponse);

        mockMvc.perform(post("/api/auth/me/roles/toggle-dm")
                        .header("Authorization", "Bearer valid.bearer.token"))
                .andExpect(status().isOk())
                .andExpect(header().exists("Set-Cookie"))
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("dungeoneer_auth_token=demoted.jwt.token")))
                .andExpect(jsonPath("$.accessToken").value("demoted.jwt.token"))
                .andExpect(jsonPath("$.user.roles.length()").value(1))
                .andExpect(jsonPath("$.user.roles[0]").value("PLAYER"));
    }

    @Test
    @DisplayName("GET /api/auth/me resolves user profile via gateway X-User-Id header without Authorization")
    void shouldGetProfileViaXUserIdHeader() throws Exception {
        UUID userId = UUID.randomUUID();
        UserProfileDto profile = new UserProfileDto(userId, "frodo@shire.com", "Frodo", LocalDate.of(1995, 9, 22), List.of(Role.PLAYER));

        when(getProfileUseCase.getProfileByUserId(userId)).thenReturn(Optional.of(profile));

        mockMvc.perform(get("/api/auth/me")
                        .header("X-User-Id", userId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("frodo@shire.com"))
                .andExpect(jsonPath("$.nickname").value("Frodo"));
    }

    @Test
    @DisplayName("GET /api/auth/me resolves user profile via dungeoneer_auth_token cookie without Authorization")
    void shouldGetProfileViaAuthCookie() throws Exception {
        UUID userId = UUID.randomUUID();
        UserProfileDto profile = new UserProfileDto(userId, "sam@shire.com", "Samwise", LocalDate.of(1994, 4, 6), List.of(Role.PLAYER));

        when(getProfileUseCase.getProfileFromToken("cookie.jwt.token")).thenReturn(Optional.of(profile));

        mockMvc.perform(get("/api/auth/me")
                        .cookie(new jakarta.servlet.http.Cookie("dungeoneer_auth_token", "cookie.jwt.token")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("sam@shire.com"))
                .andExpect(jsonPath("$.nickname").value("Samwise"));
    }

    @Test
    @DisplayName("Spring DI Annotation: AuthController and RsaOaepPasswordCipherAdapter have @Autowired on primary constructors")
    void shouldInjectBeansWithSpringAnnotationConfigApplicationContext() {
        try (var context = new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
            context.registerBean(RegisterUserUseCase.class, () -> registerUserUseCase);
            context.registerBean(LoginUserUseCase.class, () -> loginUserUseCase);
            context.registerBean(GetProfileUseCase.class, () -> getProfileUseCase);
            context.registerBean(com.dungeoneer.auth.application.port.in.UpdateUserRolesUseCase.class, () -> updateUserRolesUseCase);
            context.registerBean(com.dungeoneer.auth.application.port.in.SelfPromoteUseCase.class, () -> selfPromoteUseCase);
            context.registerBean(com.dungeoneer.auth.application.port.in.UpdateAvatarUseCase.class, () -> updateAvatarUseCase);
            context.registerBean(com.dungeoneer.auth.application.port.out.TokenProviderPort.class, () -> tokenProviderPort);
            context.register(com.dungeoneer.auth.adapter.out.security.RsaOaepPasswordCipherAdapter.class);
            context.register(AuthController.class);
            context.refresh();

            AuthController controllerBean = context.getBean(AuthController.class);
            var cipherBean = context.getBean(com.dungeoneer.auth.adapter.out.security.RsaOaepPasswordCipherAdapter.class);

            org.junit.jupiter.api.Assertions.assertNotNull(controllerBean);
            org.junit.jupiter.api.Assertions.assertNotNull(cipherBean);
            org.junit.jupiter.api.Assertions.assertFalse(cipherBean.getPublicKeyBase64().isBlank());
        }
    }
}
