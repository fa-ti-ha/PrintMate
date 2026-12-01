package com.printmate.config;

import com.printmate.pricing.*;
import com.printmate.user.Role;
import com.printmate.user.User;
import com.printmate.user.UserRepository;
import com.printmate.user.AccessRole;
import com.printmate.user.AccessRoleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

@Component
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final UserRepository userRepository;
    private final PricingRuleRepository pricingRuleRepository;
    private final PasswordEncoder passwordEncoder;
    private final AccessRoleRepository accessRoles;

    @Value("${printmate.security.admin.auto-create:false}")
    private boolean autoCreateAdmin;

    @Value("${printmate.security.admin.name:System Administrator}")
    private String adminName;

    @Value("${printmate.security.admin.email:admin@printmate.com}")
    private String adminEmail;

    @Value("${printmate.security.admin.password:}")
    private String adminPassword;

    @Value("${printmate.security.admin.phone:+8801700000000}")
    private String adminPhone;

    @Value("${printmate.security.operator.auto-create:false}")
    private boolean autoCreateOperator;

    @Value("${printmate.security.operator.name:Shop Operator}")
    private String operatorName;

    @Value("${printmate.security.operator.email:operator@printmate.com}")
    private String operatorEmail;

    @Value("${printmate.security.operator.password:}")
    private String operatorPassword;

    @Value("${printmate.security.operator.phone:+8801800000000}")
    private String operatorPhone;

    public DataInitializer(UserRepository userRepository,
                           PricingRuleRepository pricingRuleRepository,
                           PasswordEncoder passwordEncoder, AccessRoleRepository accessRoles) {
        this.userRepository = userRepository;
        this.pricingRuleRepository = pricingRuleRepository;
        this.passwordEncoder = passwordEncoder;
        this.accessRoles = accessRoles;
    }

    @Override
    public void run(String... args) {
        for (String code : List.of("ADMIN", "SELLER", "BUYER")) {
            if (!accessRoles.existsById(code)) accessRoles.save(new AccessRole(code));
        }
        initDefaultPricingRules();
        initDefaultAdmin();
        initDefaultOperator();
        // Backfill earlier databases that stored only the primary UI role.
        for (User user : userRepository.findAll()) {
            if (user.getAccessRoles().isEmpty()) {
                user.setAccessRoles(java.util.Set.of(accessRoles.findById(AccessRole.codeFor(user.getRole())).orElseThrow()));
                userRepository.save(user);
            }
        }
    }

    private void initDefaultPricingRules() {
        if (pricingRuleRepository.count() == 0) {
            log.info("Initializing default PrintMate pricing rules...");

            List<PricingRule> defaultRules = List.of(
                // A4 Black & White
                new PricingRule(ColorMode.BLACK_AND_WHITE, PaperSize.A4, PrintSides.SINGLE_SIDED, new BigDecimal("3.00"), true, "SYSTEM"),
                new PricingRule(ColorMode.BLACK_AND_WHITE, PaperSize.A4, PrintSides.DOUBLE_SIDED, new BigDecimal("5.00"), true, "SYSTEM"),

                // A4 Color
                new PricingRule(ColorMode.COLOR, PaperSize.A4, PrintSides.SINGLE_SIDED, new BigDecimal("10.00"), true, "SYSTEM"),
                new PricingRule(ColorMode.COLOR, PaperSize.A4, PrintSides.DOUBLE_SIDED, new BigDecimal("18.00"), true, "SYSTEM"),

                // A3 Black & White
                new PricingRule(ColorMode.BLACK_AND_WHITE, PaperSize.A3, PrintSides.SINGLE_SIDED, new BigDecimal("6.00"), true, "SYSTEM"),
                new PricingRule(ColorMode.BLACK_AND_WHITE, PaperSize.A3, PrintSides.DOUBLE_SIDED, new BigDecimal("10.00"), true, "SYSTEM"),

                // A3 Color
                new PricingRule(ColorMode.COLOR, PaperSize.A3, PrintSides.SINGLE_SIDED, new BigDecimal("20.00"), true, "SYSTEM"),
                new PricingRule(ColorMode.COLOR, PaperSize.A3, PrintSides.DOUBLE_SIDED, new BigDecimal("35.00"), true, "SYSTEM")
            );

            pricingRuleRepository.saveAll(defaultRules);
            log.info("Default pricing rules created successfully.");
        }
    }

    private void initDefaultAdmin() {
        if (autoCreateAdmin && !userRepository.existsByEmailIgnoreCase(adminEmail)) {
            if (adminPassword == null || adminPassword.length() < 6) throw new IllegalStateException("Set ADMIN_PASSWORD before enabling administrator creation.");
            log.info("Creating default system administrator ({})", adminEmail);
            User admin = new User(
                    adminName,
                    adminEmail.toLowerCase(),
                    passwordEncoder.encode(adminPassword),
                    adminPhone,
                    Role.ADMIN
            );
            userRepository.save(admin);
        }
    }

    private void initDefaultOperator() {
        if (autoCreateOperator && !userRepository.existsByEmailIgnoreCase(operatorEmail)) {
            if (operatorPassword == null || operatorPassword.length() < 6) throw new IllegalStateException("Set OPERATOR_PASSWORD before enabling operator creation.");
            log.info("Creating default shop operator ({})", operatorEmail);
            User operator = new User(
                    operatorName,
                    operatorEmail.toLowerCase(),
                    passwordEncoder.encode(operatorPassword),
                    operatorPhone,
                    Role.OPERATOR
            );
            userRepository.save(operator);
        }
    }
}
