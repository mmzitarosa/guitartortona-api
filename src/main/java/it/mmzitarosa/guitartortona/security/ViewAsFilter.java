package it.mmzitarosa.guitartortona.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * "Visualizza come": un admin può limitare la richiesta a un ruolo inferiore (header {@value #HEADER}).
 * Attivo solo con {@code app.view-as.enabled=true} (profilo integration): in produzione il filtro non esiste.
 * Il ruolo può solo diminuire; l'utente reale resta quello del token e finisce nell'audit.
 */
public class ViewAsFilter extends OncePerRequestFilter {

	public static final String HEADER = "X-View-As";
	private static final List<String> ROLES = List.of(Roles.ADMIN, Roles.USER, Roles.VIEWER);

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String requested = request.getHeader(HEADER);
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (requested != null && auth instanceof JwtAuthenticationToken jwtAuth && isAdmin(auth)) {
			if (!ROLES.contains(requested)) {
				response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Ruolo non valido per " + HEADER);
				return;
			}
			SecurityContextHolder.getContext().setAuthentication(new ViewAsAuthentication(jwtAuth.getToken(), requested));
		}
		chain.doFilter(request, response);
	}

	private static boolean isAdmin(Authentication auth) {
		return auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_" + Roles.ADMIN));
	}

	/** Autenticazione dell'admin ridotta al solo ruolo simulato. */
	public static class ViewAsAuthentication extends JwtAuthenticationToken {
		private final String viewAs;

		ViewAsAuthentication(Jwt jwt, String viewAs) {
			super(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + viewAs)), jwt.getClaimAsString("preferred_username"));
			this.viewAs = viewAs;
		}

		public String getViewAs() { return viewAs; }
	}

}
