package com.calinfo.naoaudit;

import com.calinfo.naoaudit.common.exception.BusinessException;
import com.calinfo.naoaudit.common.exception.ExceptionReportRegistry;
import com.calinfo.naoaudit.common.exception.impl.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Vérifie le contrat commun des erreurs HTTP sans dépendre d'un dossier d'audit particulier. */
class ErrorContractTest {
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new FixtureController())
            .setControllerAdvice(new GlobalExceptionHandler(new ExceptionReportRegistry())).build();

    @RestController
    @org.springframework.context.annotation.Profile("error-contract-test")
    @RequestMapping("/api/v1/samples")
    static class FixtureController {
        @GetMapping
        String read() {
            // Un objet interne transmis par erreur ne doit jamais apparaître dans la réponse publique.
            throw new BusinessException("sample.invalid", "A", new Object(), 3);
        }
    }

    @Test
    void exposesOnlyPublicArgumentsAndPreservesTheirPositions() throws Exception {
        mvc.perform(get("/api/v1/samples").header("Accept-Language", "fr")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("sample.invalid"))
                .andExpect(jsonPath("$.arguments[0]").value("A"))
                .andExpect(jsonPath("$.arguments[1]").value(nullValue()))
                .andExpect(jsonPath("$.arguments[2]").value(3))
                .andExpect(jsonPath("$.message").doesNotExist())
                .andExpect(jsonPath("$.exceptionOrigin").doesNotExist());
    }

    @Test
    void frameworkRetainsItsStatusAndAllowHeader() throws Exception {
        mvc.perform(post("/api/v1/samples")).andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", containsString("GET")))
                .andExpect(jsonPath("$.code").value("error.request"))
                .andExpect(jsonPath("$.arguments").isEmpty());
    }
}
