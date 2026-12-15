package fr.se2eend.backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

@SpringBootTest(properties = "auth.oidc.issuer-uri=https://id.example.com:8443/application/o/se2eend/")
@ActiveProfiles("test")
class CspConnectSrcTest {

    @Autowired private WebApplicationContext context;

    @Test
    void connectSrc_usesIssuerOrigin() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();

        mockMvc.perform(get("/api/v1/config/theme"))
                .andExpect(header().string("Content-Security-Policy",
                        containsString("connect-src 'self' https://id.example.com:8443;")));
    }
}
