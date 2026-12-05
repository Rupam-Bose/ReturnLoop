package com.returnloop.config;

import com.returnloop.borrow.BorrowTransactionRepository;
import com.returnloop.borrow.entity.BorrowStatus;
import com.returnloop.borrow.entity.BorrowTransaction;
import com.returnloop.catalog.ContainerTypeRepository;
import com.returnloop.catalog.entity.ContainerMaterial;
import com.returnloop.catalog.entity.ContainerType;
import com.returnloop.common.util.Money;
import com.returnloop.container.ContainerService;
import com.returnloop.container.dto.ContainerCreateRequest;
import com.returnloop.container.dto.ContainerResponse;
import com.returnloop.container.entity.Container;
import com.returnloop.deposit.DepositService;
import com.returnloop.notification.NotificationChannel;
import com.returnloop.partner.PartnerRepository;
import com.returnloop.partner.entity.Partner;
import com.returnloop.user.RoleRepository;
import com.returnloop.user.UserRepository;
import com.returnloop.user.entity.Role;
import com.returnloop.user.entity.RoleName;
import com.returnloop.user.entity.User;
import com.returnloop.wallet.WalletLedgerService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Order(2)
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PartnerRepository partnerRepository;
    private final ContainerTypeRepository containerTypeRepository;
    private final ContainerService containerService;
    private final DepositService depositService;
    private final WalletLedgerService walletLedgerService;
    private final BorrowTransactionRepository borrowTransactionRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final boolean seedDemoData;
    private final String demoPassword;

    public DemoDataSeeder(
            UserRepository userRepository,
            RoleRepository roleRepository,
            PartnerRepository partnerRepository,
            ContainerTypeRepository containerTypeRepository,
            ContainerService containerService,
            DepositService depositService,
            WalletLedgerService walletLedgerService,
            BorrowTransactionRepository borrowTransactionRepository,
            PasswordEncoder passwordEncoder,
            Clock clock,
            @Value("${app.seed.demo-data:false}") boolean seedDemoData,
            @Value("${app.seed.demo-password:}") String demoPassword) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.partnerRepository = partnerRepository;
        this.containerTypeRepository = containerTypeRepository;
        this.containerService = containerService;
        this.depositService = depositService;
        this.walletLedgerService = walletLedgerService;
        this.borrowTransactionRepository = borrowTransactionRepository;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.seedDemoData = seedDemoData;
        this.demoPassword = demoPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!seedDemoData || demoPassword == null || demoPassword.isBlank() || containerTypeRepository.count() > 0) {
            return;
        }

        Role sellerRole = roleRepository.findByName(RoleName.ROLE_SELLER)
                .orElseThrow(() -> new IllegalStateException("ROLE_SELLER not found"));
        Role buyerRole = roleRepository.findByName(RoleName.ROLE_BUYER)
                .orElseThrow(() -> new IllegalStateException("ROLE_BUYER not found"));

        ContainerType riceBowl = saveType(
                "Rice Bowl 750ml", ContainerMaterial.PLASTIC, "50.00", "10.00", 3);
        ContainerType tiffinBox = saveType(
                "Steel Tiffin Box", ContainerMaterial.STEEL, "100.00", "15.00", 5);
        ContainerType glassCup = saveType(
                "Glass Cup 350ml", ContainerMaterial.GLASS, "40.00", "5.00", 2);
        List<ContainerType> allTypes = List.of(riceBowl, tiffinBox, glassCup);

        Partner dhanmondi = createSellerAndPartner(
                "seller.dhanmondi@returnloop.demo",
                "Dhanmondi Seller",
                "01711000001",
                "Dhanmondi Kacchi House",
                "House 12, Satmasjid Road, Dhanmondi, Dhaka",
                sellerRole,
                allTypes);
        Partner campus = createSellerAndPartner(
                "seller.campus@returnloop.demo",
                "Campus Seller",
                "01711000002",
                "Campus Cafeteria Kiosk",
                "TSC Ground Floor, Dhaka University",
                sellerRole,
                allTypes);

        User buyer = createBuyer(
                "buyer@returnloop.demo", "Demo Buyer", "01722000001", buyerRole, NotificationChannel.EMAIL);
        User lateBuyer = createBuyer(
                "late.buyer@returnloop.demo", "Overdue Demo Buyer", "01722000002", buyerRole, NotificationChannel.SMS);

        walletLedgerService.topUp(buyer.getId(), new BigDecimal("500.00"));
        walletLedgerService.topUp(lateBuyer.getId(), new BigDecimal("300.00"));

        ContainerResponse dhanmondiBowl1 = containerService.create(
                new ContainerCreateRequest(riceBowl.getId(), dhanmondi.getId()));
        ContainerResponse dhanmondiBowl2 = containerService.create(
                new ContainerCreateRequest(riceBowl.getId(), dhanmondi.getId()));
        ContainerResponse dhanmondiTiffin = containerService.create(
                new ContainerCreateRequest(tiffinBox.getId(), dhanmondi.getId()));
        ContainerResponse dhanmondiCup = containerService.create(
                new ContainerCreateRequest(glassCup.getId(), dhanmondi.getId()));

        ContainerResponse campusBowl = containerService.create(
                new ContainerCreateRequest(riceBowl.getId(), campus.getId()));
        ContainerResponse campusTiffin = containerService.create(
                new ContainerCreateRequest(tiffinBox.getId(), campus.getId()));

        // Seed 1 overdue borrow (3 days late -> 30.00 BDT late fee at return)
        Container overdueContainer = containerService.markBorrowed(dhanmondiBowl1.id());
        BigDecimal deposit = Money.of(depositService.calculateDeposit(riceBowl));
        LocalDateTime now = LocalDateTime.now(clock);

        BorrowTransaction overdueBorrow = new BorrowTransaction();
        overdueBorrow.setBuyer(lateBuyer);
        overdueBorrow.setContainer(overdueContainer);
        overdueBorrow.setIssuedByPartner(dhanmondi);
        overdueBorrow.setDepositAmount(deposit);
        overdueBorrow.setBorrowedAt(now.minusDays(6));
        overdueBorrow.setDueDate(now.minusDays(3));
        overdueBorrow.setStatus(BorrowStatus.ACTIVE);
        BorrowTransaction savedBorrow = borrowTransactionRepository.save(overdueBorrow);

        walletLedgerService.lockEscrow(lateBuyer.getId(), deposit, savedBorrow);

        log.info("Seeded demo sellers: seller.dhanmondi@returnloop.demo, seller.campus@returnloop.demo");
        log.info("Seeded demo buyers: buyer@returnloop.demo (500.00 BDT), late.buyer@returnloop.demo (overdue borrow #{})",
                savedBorrow.getId());
        log.info("Seeded demo containers (QR UUIDs): dhanmondiBowl1={} (OVERDUE), dhanmondiBowl2={}, dhanmondiTiffin={}, dhanmondiCup={}, campusBowl={}, campusTiffin={}",
                dhanmondiBowl1.qrCodeUuid(),
                dhanmondiBowl2.qrCodeUuid(),
                dhanmondiTiffin.qrCodeUuid(),
                dhanmondiCup.qrCodeUuid(),
                campusBowl.qrCodeUuid(),
                campusTiffin.qrCodeUuid());
    }

    private ContainerType saveType(
            String name,
            ContainerMaterial material,
            String baseDeposit,
            String dailyLateFee,
            int maxBorrowDays) {
        ContainerType type = new ContainerType();
        type.setTypeName(name);
        type.setMaterial(material);
        type.setBaseDeposit(new BigDecimal(baseDeposit));
        type.setDailyLateFee(new BigDecimal(dailyLateFee));
        type.setMaxBorrowDays(maxBorrowDays);
        return containerTypeRepository.save(type);
    }

    private Partner createSellerAndPartner(
            String email,
            String fullName,
            String phone,
            String businessName,
            String address,
            Role sellerRole,
            List<ContainerType> supportedTypes) {
        User seller = new User();
        seller.setEmail(email);
        seller.setPasswordHash(passwordEncoder.encode(demoPassword));
        seller.setFullName(fullName);
        seller.setPhone(phone);
        seller.setNotificationChannel(NotificationChannel.EMAIL);
        seller.setEnabled(true);
        seller.setCreatedAt(LocalDateTime.now(clock));
        seller.setRole(sellerRole);
        User savedSeller = userRepository.save(seller);

        Partner partner = new Partner();
        partner.setUser(savedSeller);
        partner.setBusinessName(businessName);
        partner.setAddress(address);
        partner.setContactNumber(phone);
        partner.setActive(true);
        partner.setCreatedAt(LocalDateTime.now(clock));
        partner.setSupportedTypes(new HashSet<>(supportedTypes));
        return partnerRepository.save(partner);
    }

    private User createBuyer(
            String email,
            String fullName,
            String phone,
            Role buyerRole,
            NotificationChannel channel) {
        User buyer = new User();
        buyer.setEmail(email);
        buyer.setPasswordHash(passwordEncoder.encode(demoPassword));
        buyer.setFullName(fullName);
        buyer.setPhone(phone);
        buyer.setNotificationChannel(channel);
        buyer.setEnabled(true);
        buyer.setCreatedAt(LocalDateTime.now(clock));
        buyer.setRole(buyerRole);
        return userRepository.save(buyer);
    }
}
