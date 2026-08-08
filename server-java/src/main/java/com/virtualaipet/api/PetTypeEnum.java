package com.virtualaipet.api;

/**
 * The public pet visual/type contract. Database storage continues to use the
 * established {@code pet.species} column so a pet has one authoritative type.
 */
public enum PetTypeEnum {
    DOG,
    CAT;

    /** Historical rows created before type selection are rendered as DOG. */
    public static PetTypeEnum fromDatabase(String value) {
        return "CAT".equalsIgnoreCase(value) ? CAT : DOG;
    }
}
