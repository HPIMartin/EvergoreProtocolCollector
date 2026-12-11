package dev.schoenberg.evergore.protocolParser.rest.controller.api.wire;

import java.util.Optional;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.schoenberg.evergore.protocolParser.businessLogic.account.Role;

import static org.assertj.core.api.Assertions.assertThat;

class RoleWireNamesTest {
	@ParameterizedTest
	@CsvSource({"MEMBER,member", "TRADER,trader", "ADMIN,admin"})
	void namesEachRoleOnTheWire(Role role, String wireName) {
		String named = RoleWireNames.of(role);

		assertThat(named).isEqualTo(wireName);
	}

	@ParameterizedTest
	@CsvSource({"member,MEMBER", "trader,TRADER", "admin,ADMIN"})
	void readsEachWireNameAsItsRole(String wireName, Role role) {
		Optional<Role> parsed = RoleWireNames.parse(wireName);

		assertThat(parsed).contains(role);
	}
}
