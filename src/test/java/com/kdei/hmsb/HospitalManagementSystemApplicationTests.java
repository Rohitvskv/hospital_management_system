package com.kdei.hmsb;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class HospitalManagementSystemApplicationTests extends PostgresTestSupport {

	@Test
	void contextLoads() {
	}

}
