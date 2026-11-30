package it.domrita.meevy.user.role;

/*
 * Stato globale dell'account.
 *
 * È distinto dalle eventuali espulsioni da un singolo gruppo:
 * SUSPENDED e BANNED riguardano l'intera piattaforma.
 */
public enum AccountStatus {
    ACTIVE,
    SUSPENDED,
    BANNED
}