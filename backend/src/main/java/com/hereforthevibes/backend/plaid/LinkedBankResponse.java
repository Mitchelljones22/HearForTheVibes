package com.hereforthevibes.backend.plaid;

/** A linked bank as the browser sees it. Never includes the access token or item ID. */
public record LinkedBankResponse(Long id, String institutionName, String linkedAt) {
    public static LinkedBankResponse from(PlaidItem item) {
        return new LinkedBankResponse(item.getId(), item.getInstitutionName(), item.getLinkedAt().toString());
    }
}
