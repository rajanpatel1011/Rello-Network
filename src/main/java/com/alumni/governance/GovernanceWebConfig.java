package com.alumni.governance;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class GovernanceWebConfig implements WebMvcConfigurer {
    private final SessionGovernanceInterceptor sessionGovernanceInterceptor;

    public GovernanceWebConfig(SessionGovernanceInterceptor sessionGovernanceInterceptor) {
        this.sessionGovernanceInterceptor = sessionGovernanceInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(sessionGovernanceInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns(
                        "/css/**",
                        "/js/**",
                        "/images/**",
                        "/favicon.ico",
                        "/error",
                        "/login",
                        "/login.jsp",
                        "/Login",
                        "/logout",
                        "/LogoutSERVLET",
                        "/signup",
                        "/signup.jsp",
                        "/reverify",
                        "/EmailVerificationSERVLET",
                        "/EmailVerificationCodeSERVLET",
                        "/SignupSERVLET",
                        "/admin/**",
                        "/AdminLoginSERVLET",
                        "/AdminLogoutSERVLET",
                        "/UpdateUserAppSERVLET",
                        "/DeleteUserAppSERVLET",
                        "/InitUserSERVLET",
                        "/InitModDisplaySERVLET",
                        "/BecomemInitModSERVLET",
                        "/UserAppDiaplySERVLET"
                );
    }
}
