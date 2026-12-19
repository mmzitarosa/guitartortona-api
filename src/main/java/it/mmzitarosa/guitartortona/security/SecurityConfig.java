package it.mmzitarosa.guitartortona.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.autoconfigure.security.servlet.EndpointRequest;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * API stateless protetta da JWT emessi da Keycloak (resource server).
 * <ul>
 *   <li>GET /api/v1/**: app-user, app-admin, app-viewer</li>
 *   <li>POST/PUT/PATCH /api/v1/**: app-user, app-admin</li>
 *   <li>DELETE /api/v1/**: app-admin; GET /api/v1/audit: app-admin</li>
 *   <li>actuator: sulla porta di management separata (non esposta) e' libero per probe/Prometheus; sulla porta dell'API solo health e' pubblico, il resto richiede app-admin</li>
 *   <li>tutto il resto: negato</li>
 * </ul>
 * Con {@code app.security.enabled=false} (SOLO sviluppo locale) tutte le richieste sono consentite.
 */
@Slf4j
@Configuration @EnableWebSecurity
public class SecurityConfig {

	@Value("${app.security.enabled:true}") private boolean securityEnabled;
	@Value("${app.security.roles-client:}") private String rolesClient;
	@Value("${app.view-as.enabled:false}") private boolean viewAsEnabled;
	@Value("${app.cors.allowed-origins:}") private List<String> allowedOrigins;
	// Porta actuator separata (es. 8081): raggiungibile solo dentro il cluster, non esposta dall'Ingress. -1 = stessa porta dell'API
	@Value("${management.server.port:-1}") private int managementPort;

	@Bean public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		http
				.csrf(AbstractHttpConfigurer::disable) // API stateless con Bearer token: nessun cookie di sessione
				.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.cors(Customizer.withDefaults());

		if (!securityEnabled) {
			log.warn("!!! app.security.enabled=false: AUTENTICAZIONE DISABILITATA. Usare solo in sviluppo locale !!!");
			return http.authorizeHttpRequests(a -> a.anyRequest().permitAll()).build();
		}

		if (viewAsEnabled) {
			log.warn("app.view-as.enabled=true: gli admin possono simulare un ruolo inferiore (X-View-As). Solo per ambienti di test");
			http.addFilterAfter(new ViewAsFilter(), BearerTokenAuthenticationFilter.class);
		}

		return http
				.authorizeHttpRequests(a -> a
						.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
						.requestMatchers(onManagementPort()).permitAll()
						.requestMatchers(EndpointRequest.to(HealthEndpoint.class)).permitAll()
						.requestMatchers(HttpMethod.GET, "/fonts/**", "/images/**").permitAll()
						.requestMatchers(EndpointRequest.toAnyEndpoint()).hasRole(Roles.ADMIN)
						// Il registro di audit si consulta solo da admin
						.requestMatchers(HttpMethod.GET, "/api/v1/audit/**").hasRole(Roles.ADMIN)
						// Gli elementi archiviati (eliminati) e il loro ripristino sono riservati agli admin
						.requestMatchers(HttpMethod.GET, "/api/v1/archive/incomingInvoices", "/api/v1/archive/usedReceipts", "/api/v1/archive/ledger", "/api/v1/archive/payments").hasRole(Roles.ADMIN)
						.requestMatchers(HttpMethod.PATCH, "/api/v1/incomingInvoice/*/restore", "/api/v1/usedReceipt/*/restore", "/api/v1/ledgerEntry/*/restore",
								"/api/v1/payment/*/restore", "/api/v1/payment/*/unconfirm", "/api/v1/payment/*/ledger/*").hasRole(Roles.ADMIN)
						// L'anagrafica clienti (dati personali) si gestisce solo da admin; la scelta di un cliente nella ricevuta usa GET /customers
						.requestMatchers("/api/v1/customer/**", "/api/v1/archive/customers").hasRole(Roles.ADMIN)
						// La scelta sul brogliaccio dopo la modifica di una ricevuta registrata spetta all'admin
						.requestMatchers(HttpMethod.PATCH, "/api/v1/usedReceipt/*/ledger/*").hasRole(Roles.ADMIN)
						// Fatture, ricevute dell'usato, anagrafica clienti e brogliaccio contengono costi o dati personali: vietati ai viewer
						.requestMatchers(HttpMethod.GET, "/api/v1/incomingInvoice/**", "/api/v1/incomingInvoices", "/api/v1/archive/**",
								"/api/v1/usedReceipt/**", "/api/v1/usedReceipts", "/api/v1/customers",
								"/api/v1/ledger/**", "/api/v1/ledgerEntry/**", "/api/v1/payments/**", "/api/v1/payment/**").hasAnyRole(Roles.USER, Roles.ADMIN)
						.requestMatchers(HttpMethod.GET, "/api/v1/**").hasAnyRole(Roles.VIEWER, Roles.USER, Roles.ADMIN)
						// Righe prodotto di fatture e ricevute e rate: l'operatore elimina solo in bozza, se non pagate o per le vendite di oggi (regola nei servizi)
						.requestMatchers(HttpMethod.DELETE, "/api/v1/payment/*", "/api/v1/incomingInvoice/*/product/*", "/api/v1/usedReceipt/*/product/*", "/api/v1/sale/*")
						.hasAnyRole(Roles.USER, Roles.ADMIN)
						.requestMatchers(HttpMethod.DELETE, "/api/v1/**").hasRole(Roles.ADMIN)
						.requestMatchers(HttpMethod.POST, "/api/v1/**").hasAnyRole(Roles.USER, Roles.ADMIN)
						.requestMatchers(HttpMethod.PUT, "/api/v1/**").hasAnyRole(Roles.USER, Roles.ADMIN)
						.requestMatchers(HttpMethod.PATCH, "/api/v1/**").hasAnyRole(Roles.USER, Roles.ADMIN)
						.anyRequest().denyAll())
				.oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(new KeycloakRolesConverter(rolesClient))))
				.build();
	}

	private RequestMatcher onManagementPort() {
		RequestMatcher port = request -> managementPort > 0 && request.getLocalPort() == managementPort;
		return new AndRequestMatcher(EndpointRequest.toAnyEndpoint(), port);
	}

	@Bean public CorsConfigurationSource corsConfigurationSource() {
		CorsConfiguration config = new CorsConfiguration();
		config.setAllowedOrigins(allowedOrigins.stream().filter(o -> !o.isBlank()).toList());
		config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
		config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", ViewAsFilter.HEADER));
		config.setMaxAge(3600L);

		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/**", config);
		return source;
	}

}
