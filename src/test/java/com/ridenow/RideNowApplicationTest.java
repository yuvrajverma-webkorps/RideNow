package com.ridenow;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.boot.SpringApplication;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;

class RideNowApplicationTest {
    @Test
    void mainPassesApplicationClassToSpringBoot() {
        try (MockedStatic<SpringApplication> spring = mockStatic(SpringApplication.class)) {
            spring.when(() -> SpringApplication.run(eq(RideNowApplication.class),
                    org.mockito.ArgumentMatchers.any(String[].class))).thenReturn(null);
            RideNowApplication.main(new String[]{"--spring.main.web-application-type=none"});
            spring.verify(() -> SpringApplication.run(eq(RideNowApplication.class),
                    org.mockito.AdditionalMatchers.aryEq(new String[]{"--spring.main.web-application-type=none"})));
        }
    }
}
