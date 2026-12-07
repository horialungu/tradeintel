package com.gti.user;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class AuthApiTest {

    @Autowired
    MockMvc mvc;

    private static String creds(String user, String pass) {
        return "{\"username\":\"" + user + "\",\"password\":\"" + pass + "\"}";
    }

    private void register(String user, String pass) throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(creds(user, pass)))
            .andExpect(status().isCreated());
    }

    private String login(String user, String pass) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(creds(user, pass)))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    @Test
    void registerLoginAndMeWorkEndToEnd() throws Exception {
        register("alice", "correct horse battery");
        String token = login("alice", "correct horse battery");

        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.username").value("alice"))
            .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    void usernameIsCaseInsensitiveAndNewAccountsAreNeverAdmins() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"Bob\",\"password\":\"another good one\",\"role\":\"ADMIN\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.username").value("bob"))
            .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    void theConfiguredAdministratorCanLogInWithTheAdminRole() throws Exception {
        String token = login("boss", "Str0ng-admin-pass");
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
            .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void aDuplicateUsernameIsRejected() throws Exception {
        register("carol", "a long enough password");
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(creds("CAROL", "a long enough password")))
            .andExpect(status().isConflict());
    }

    @Test
    void weakOrMalformedRegistrationsAreRejected() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(creds("dave", "short")))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message", containsString("at least 8")));
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(creds("x", "a long enough password")))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(creds("bad name!", "a long enough password")))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("not json"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void wrongPasswordAndUnknownUserGiveTheSameAnswer() throws Exception {
        register("erin", "a long enough password");
        String wrong = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(creds("erin", "wrong password!")))
            .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        String unknown = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(creds("nobody-here", "wrong password!")))
            .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(JsonPath.<String>read(wrong, "$.message"))
            .isEqualTo(JsonPath.<String>read(unknown, "$.message")); // no way to tell which usernames exist
    }

    @Test
    void repeatedFailuresLockTheAccountTemporarily() throws Exception {
        register("frank", "a long enough password");
        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(creds("frank", "wrong password!")))
                .andExpect(status().isUnauthorized());
        }
        // even the correct password is refused while locked
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(creds("frank", "a long enough password")))
            .andExpect(status().isTooManyRequests());
    }

    @Test
    void meRejectsMissingTamperedAndNonBearerTokens() throws Exception {
        register("gina", "a long enough password");
        String token = login("gina", "a long enough password");
        String tampered = token.substring(0, token.length() - 3) + (token.endsWith("AAA") ? "BBB" : "AAA");

        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + tampered)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", "Basic " + token)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer not.a.jwt")).andExpect(status().isUnauthorized());
    }
}