package com.virtualaipet.outing;

public record PetOutingDecision(
    OutingDecision decision,
    String matchedBranch
) {}
