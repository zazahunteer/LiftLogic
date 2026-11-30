package com.liftlogic.app.data.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** What the built-in AI makes of the server's words, and which model name it accepts. */
public class BuiltInAiTest {

    @Test
    public void appCheckRefusalsAreNamed() {
        // The first text is the documented answer since App Check became mandatory on 2026-11-02.
        for (String message : new String[]{
                "PERMISSION_DENIED: To access this model, you must enforce Firebase App Check.",
                "Firebase App Check token is invalid."}) {
            AiError error = BuiltInAiProvider.refusal(message);
            assertEquals(AiError.Kind.UNAVAILABLE, error.kind);
            assertEquals(BuiltInAiProvider.CODE_APP_CHECK, error.providerCode);
        }
    }

    @Test
    public void aSwitchedOffServiceIsNotAKeyProblemOfTheUser() {
        for (String message : new String[]{
                "PERMISSION_DENIED: Firebase AI Logic has been deactivated in this project.",
                "Permission denied on the service"}) {
            AiError error = BuiltInAiProvider.refusal(message);
            assertEquals(AiError.Kind.UNAVAILABLE, error.kind);
            assertNull(error.providerCode);
        }
    }

    @Test
    public void aMissingModelIsNamed() {
        assertEquals(AiError.Kind.MODEL_UNAVAILABLE, BuiltInAiProvider.refusal(
                "models/gemini-9-flash is not found for API version v1beta").kind);
    }

    @Test
    public void otherProblemsAreLeftToTheirClass() {
        assertNull(BuiltInAiProvider.refusal("Internal error encountered."));
        assertNull(BuiltInAiProvider.refusal(null));
    }

    @Test
    public void aStrangeModelNameFallsBackToTheBuiltInOne() {
        assertEquals("gemini-4-flash", BuiltInModel.choose("gemini-4-flash"));
        for (String wrong : new String[]{null, "", "gpt-5", "gemini-", "Gemini 4", "gemini-4/../../x", " gemini-4-flash"}) {
            assertEquals(BuiltInModel.DEFAULT, BuiltInModel.choose(wrong));
        }
    }
}
