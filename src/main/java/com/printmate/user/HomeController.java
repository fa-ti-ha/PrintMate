package com.printmate.user;

import com.printmate.common.exception.InvalidOperationException;
import com.printmate.auth.CustomUserDetails;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.printmate.pricing.PricingRuleRepository;
import com.printmate.pricing.DiscountPolicyService;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class HomeController {

    private final UserService userService;
    private final PricingRuleRepository pricingRuleRepository;
    private final DiscountPolicyService discountPolicies;

    public HomeController(UserService userService, PricingRuleRepository pricingRuleRepository, DiscountPolicyService discountPolicies) {
        this.userService = userService;
        this.pricingRuleRepository = pricingRuleRepository;
        this.discountPolicies = discountPolicies;
    }

    @GetMapping("/")
    public String index(Model model) {
        model.addAttribute("rules", pricingRuleRepository.findByActiveTrue());
        return "index";
    }

    @GetMapping("/pricing-plans")
    public String pricingPlans(Model model) {
        model.addAttribute("bulkDiscount", discountPolicies.getSettings());
        model.addAttribute("rules", pricingRuleRepository.findAllByOrderByPaperSizeAscColorModeAsc());
        return "pricing-plans";
    }

    @GetMapping("/dashboard")
    public String dashboard(@AuthenticationPrincipal CustomUserDetails principal) {
        return "redirect:" + principal.getUser().getRole().getDashboardPath();
    }

    @GetMapping("/login")
    public String login(@RequestParam(value = "error", required = false) String error,
                        @RequestParam(value = "logout", required = false) String logout,
                        Model model) {
        if (error != null) {
            model.addAttribute("errorMessage", "Invalid email or password. Please try again.");
        }
        if (logout != null) {
            model.addAttribute("logoutMessage", "You have been logged out successfully.");
        }
        return "auth/login";
    }

    @GetMapping("/register")
    public String registerForm(Model model) {
        model.addAttribute("userForm", new com.printmate.common.dto.AuthDtos.RegisterRequest("", "", "", ""));
        return "auth/register";
    }

    @PostMapping("/register")
    public String registerSubmit(@Valid @ModelAttribute("userForm") com.printmate.common.dto.AuthDtos.RegisterRequest form,
                                 BindingResult bindingResult,
                                 RedirectAttributes redirectAttributes,
                                 Model model) {
        if (bindingResult.hasErrors()) {
            return "auth/register";
        }
        try {
            userService.registerCustomer(form.fullName(), form.email(), form.password(), form.phone());
            redirectAttributes.addFlashAttribute("successMessage", "Account created successfully! Please sign in.");
            return "redirect:/login";
        } catch (InvalidOperationException e) {
            model.addAttribute("errorMessage", e.getMessage());
            return "auth/register";
        }
    }
}

