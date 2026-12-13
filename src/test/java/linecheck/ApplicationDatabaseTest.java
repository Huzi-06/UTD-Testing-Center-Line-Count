package linecheck;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:application;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class ApplicationDatabaseTest {
    @Autowired LineController controller;

    @Test
    void applicationStartsWithDatabaseConnected() {
        assertNotNull(controller.status().get("open"));
    }
}
