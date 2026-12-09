package zm.kalulu.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import zm.kalulu.domain.*;
import zm.kalulu.repo.DriverProfileRepository;
import zm.kalulu.repo.MenuItemRepository;
import zm.kalulu.repo.RestaurantRepository;
import zm.kalulu.repo.UserRepository;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Runs when the server starts.
 *  - Always: creates the first admin account (from kalulu.admin settings) if missing.
 *  - If kalulu.seed-demo=true: creates demo accounts so you can test every part of the app.
 *
 * Demo logins (password for all: demo123):
 *   Customer   0971000001
 *   Restaurant 0971000002  (Kalulu Grill, Cairo Road, Lusaka - approved, 6 menu items)
 *   Bike driver 0971000003 (background check CLEARED)
 *   Car driver  0971000004 (background check CLEARED)
 *   Business   0971000005
 */
@Component
public class DataSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final UserRepository users;
    private final RestaurantRepository restaurants;
    private final MenuItemRepository menu;
    private final DriverProfileRepository drivers;
    private final PasswordEncoder encoder;
    private final KaluluProperties props;

    public DataSeeder(UserRepository users, RestaurantRepository restaurants, MenuItemRepository menu,
                      DriverProfileRepository drivers, PasswordEncoder encoder, KaluluProperties props) {
        this.users = users;
        this.restaurants = restaurants;
        this.menu = menu;
        this.drivers = drivers;
        this.encoder = encoder;
        this.props = props;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        KaluluProperties.Admin a = props.admin();
        User admin = users.findByPhone(a.phone()).orElse(null);
        if (admin == null) {
            user(a.name(), a.phone(), a.password(), Role.ADMIN);
            log.info("Created admin account {}", a.phone());
        } else if (!encoder.matches(a.password(), admin.getPasswordHash())) {
            // KALULU_ADMIN_PASSWORD changed since the account was created: use the new one.
            admin.setPasswordHash(encoder.encode(a.password()));
            users.save(admin);
            log.info("Updated admin password for {}", a.phone());
        }
        if (!props.seedDemo() || users.existsByPhone("0971000001")) return;

        user("Demo Customer", "0971000001", "demo123", Role.CUSTOMER);
        User owner = user("Demo Restaurant Owner", "0971000002", "demo123", Role.RESTAURANT);
        User bike = user("Demo Bike Driver", "0971000003", "demo123", Role.DRIVER);
        User car = user("Demo Car Driver", "0971000004", "demo123", Role.DRIVER);
        user("Demo Shop (Business)", "0971000005", "demo123", Role.BUSINESS);

        Restaurant r = new Restaurant();
        r.setOwner(owner);
        r.setName("Kalulu Grill");
        r.setDescription("Nshima, grilled chicken, T-bone and village chicken.");
        r.setAddress("Cairo Road, Lusaka");
        r.setLat(-15.4167);
        r.setLng(28.2833);
        r.setCity("Lusaka");
        r.setApproved(true);
        r.setPayoutNumber("0971000002");
        r.setPayoutNetwork("AIRTEL");
        restaurants.save(r);

        item(r, "Nshima with Village Chicken", "Mains", 95);
        item(r, "Nshima with T-bone", "Mains", 120);
        item(r, "Quarter Chicken & Chips", "Mains", 75);
        item(r, "Kapenta with Nshima", "Mains", 60);
        item(r, "Chikanda (African polony)", "Sides", 25);
        item(r, "Maheu 500ml", "Drinks", 15);

        driver(bike, VehicleType.BIKE, null);
        driver(car, VehicleType.CAR, "ABC 1234");
        log.info("Demo data created (password demo123)");
    }

    private User user(String name, String phone, String password, Role role) {
        User u = new User();
        u.setFullName(name);
        u.setPhone(phone);
        u.setPasswordHash(encoder.encode(password));
        u.setRole(role);
        u.setCity("Lusaka");
        return users.save(u);
    }

    private void item(Restaurant r, String name, String category, int price) {
        MenuItem m = new MenuItem();
        m.setRestaurant(r);
        m.setName(name);
        m.setCategory(category);
        m.setPrice(BigDecimal.valueOf(price));
        menu.save(m);
    }

    private void driver(User u, VehicleType type, String plate) {
        DriverProfile d = new DriverProfile();
        d.setUser(u);
        d.setVehicleType(type);
        d.setPlateNumber(plate);
        d.setLicenceNumber("DEMO-LIC-" + u.getId());
        d.setNrcNumber("000000/10/1");
        d.setPoliceClearanceNumber("DEMO-PC-" + u.getId());
        d.setConsentToBackgroundCheck(true);
        d.setConsentAt(Instant.now());
        d.setCheckStatus(CheckStatus.CLEARED);
        d.setCheckedAt(Instant.now());
        d.setCity("Lusaka");
        d.setMobileMoneyNumber(u.getPhone());
        d.setMobileMoneyNetwork("MTN");
        d.setLat(-15.42);
        d.setLng(28.29);
        drivers.save(d);
    }
}
