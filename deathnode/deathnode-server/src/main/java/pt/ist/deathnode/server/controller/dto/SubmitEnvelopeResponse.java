package pt.ist.deathnode.server.controller.dto;

/**
 * response for submitting a secure envelope.
 *
 * <p>status is either {@code ACCEPTED} or {@code REJECTED}. if rejected, message
 * may contain a short explanation.
 */
public record SubmitEnvelopeResponse(
        String status,
        String message
) {
    public static SubmitEnvelopeResponse accepted() {
        return new SubmitEnvelopeResponse("ACCEPTED", null);
    }

    public static SubmitEnvelopeResponse rejected(String message) {
        return new SubmitEnvelopeResponse("REJECTED", message);
    }
}
