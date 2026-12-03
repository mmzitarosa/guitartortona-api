package it.mmzitarosa.guitartortona.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ViewAsFilterTest {

	@AfterEach void clear() { SecurityContextHolder.clearContext(); }

	private MockHttpServletResponse run(String role, String viewAs) throws Exception {
		Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").claim("preferred_username", "matteo").build();
		SecurityContextHolder.getContext().setAuthentication(
				new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + role)), "matteo"));
		MockHttpServletRequest request = new MockHttpServletRequest();
		if (viewAs != null) request.addHeader(ViewAsFilter.HEADER, viewAs);
		MockHttpServletResponse response = new MockHttpServletResponse();
		new ViewAsFilter().doFilter(request, response, new MockFilterChain());
		return response;
	}

	@Test void adminDowngradesToRequestedRole() throws Exception {
		run(Roles.ADMIN, Roles.VIEWER);
		var auth = SecurityContextHolder.getContext().getAuthentication();
		assertEquals(List.of("ROLE_" + Roles.VIEWER), auth.getAuthorities().stream().map(Object::toString).toList());
		assertInstanceOf(ViewAsFilter.ViewAsAuthentication.class, auth);
	}

	@Test void nonAdminCannotEscalate() throws Exception {
		run(Roles.USER, Roles.ADMIN);
		var auth = SecurityContextHolder.getContext().getAuthentication();
		assertEquals(List.of("ROLE_" + Roles.USER), auth.getAuthorities().stream().map(Object::toString).toList());
	}

	@Test void invalidRoleIsRejected() throws Exception {
		assertEquals(400, run(Roles.ADMIN, "root").getStatus());
	}

	@Test void clientRolesOnlyForOwnClient() {
		var converter = new KeycloakRolesConverter("web-int");
		java.util.function.BiFunction<String, String, List<String>> roles = (azp, client) -> converter.convert(
				Jwt.withTokenValue("t").header("alg", "none").claim("azp", azp)
						.claim("roles", List.of("app-admin"))
						.claim("resource_access", java.util.Map.of(client, java.util.Map.of("roles", List.of("app-user"))))
						.build()).getAuthorities().stream().map(Object::toString).toList();
		assertEquals(List.of("ROLE_app-user"), roles.apply("web-int", "web-int"));
		assertEquals(List.of(), roles.apply("web", "web-int"));
		assertEquals(List.of(), roles.apply("web-int", "altro"));
	}

}
