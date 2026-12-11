package net.dvmn2.dsitplugin.model;

import java.util.UUID;

/**
 * One link of a player stack: the upper player sits on the lower one through a spacer entity.
 *
 * @param lower  UUID of the player that carries
 * @param upper  UUID of the player that sits
 * @param spacer UUID of the invisible spacer entity between them
 */
public record PlayerLink(UUID lower, UUID upper, UUID spacer) {
}
