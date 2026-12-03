package it.mmzitarosa.guitartortona.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Converte i realm role di Keycloak in authority Spring ("ROLE_&lt;nome&gt;").
 * Con {@code app.security.roles-client} usa invece i client role di quel client (vedi costruttore).
 * Legge il claim "roles" (mapper dedicato sul client) e, in alternativa, "realm_access.roles" (claim standard di Keycloak).
 */
public class KeycloakRolesConverter implements Converter<Jwt, AbstractAuthenticationToken> {

	private final JwtAuthenticationConverter delegate = new JwtAuthenticationConverter();

	private final String rolesClient;

	public KeycloakRolesConverter() { this(null); }

	/**
	 * @param rolesClient se valorizzato (ambienti di test) i ruoli sono i client role di quel client, il token deve
	 *                    essere stato emesso per lo stesso client (azp) e i realm role sono ignorati
	 */
	public KeycloakRolesConverter(String rolesClient) {
		this.rolesClient = rolesClient == null || rolesClient.isBlank() ? null : rolesClient;
		delegate.setJwtGrantedAuthoritiesConverter(this::extractAuthorities);
		delegate.setPrincipalClaimName("preferred_username");
	}

	@Override public AbstractAuthenticationToken convert(Jwt jwt) {
		return delegate.convert(jwt);
	}

	private Collection<GrantedAuthority> extractAuthorities(Jwt jwt) {
		if (rolesClient != null) return clientAuthorities(jwt);
		Set<String> roles = new LinkedHashSet<>(asStringList(jwt.getClaim("roles")));

		Object realmAccess = jwt.getClaim("realm_access");
		if (realmAccess instanceof Map<?, ?> map) roles.addAll(asStringList(map.get("roles")));

		return roles.stream().<GrantedAuthority>map(r -> new SimpleGrantedAuthority("ROLE_" + r)).toList();
	}

	private Collection<GrantedAuthority> clientAuthorities(Jwt jwt) {
		if (!rolesClient.equals(jwt.getClaimAsString("azp"))) return List.of();
		if (!(jwt.getClaim("resource_access") instanceof Map<?, ?> access) || !(access.get(rolesClient) instanceof Map<?, ?> client)) return List.of();
		return asStringList(client.get("roles")).stream().<GrantedAuthority>map(r -> new SimpleGrantedAuthority("ROLE_" + r)).toList();
	}

	private static List<String> asStringList(Object value) {
		if (value instanceof Collection<?> c) return c.stream().filter(String.class::isInstance).map(String.class::cast).toList();
		return List.of();
	}

}
