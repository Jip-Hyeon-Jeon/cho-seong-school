package com.jiphyeonjeon.choseongschool;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
		"spring.datasource.hikari.jdbc-url=jdbc:h2:mem:context",
		"spring.datasource.hikari.driver-class-name=org.h2.Driver",
		"spring.datasource.hikari.username=sa",
		"spring.datasource.hikari.password=",
		"lobby.bind-address=127.0.0.1",
		"lobby.port=0" })
class ChoSeongSchoolApplicationTests {

	@Test
	void contextLoads() {
	}

}
