package com.example.aispringboot.config;


import cn.hutool.core.text.AntPathMatcher;
import com.example.aispringboot.util.JwtAuthticationFiter;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.util.matcher.RequestMatcher;

@Configuration  //配置类注解
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {


    private static final AntPathMatcher antPathMatcher = new AntPathMatcher();

    /**
     * 完全公开的接口（任何请求方法都放行）。
     * 这份清单是唯一来源：JWT 过滤器的 shouldNotFilter 和下面的授权规则都读它，
     * 避免出现“过滤器认为可以匿名访问、授权规则却把请求拦下来返回 403”的不一致。
     */
    private static final String[] PUBLIC_PATHS = {
            "/",
            "/error",
            "/api/test",
            "/api/user/login",
            "/api/user/add",
            // 上传的图片要能被 <img> 直接访问，而 img 标签不会带 token
            "/files/**"
    };

    /**
     * 只对 GET 公开的接口：知识库的浏览不需要登录，
     * 但对同一路径的 POST/PUT/DELETE 仍然必须带 token 且是管理员。
     */
    private static final String[] PUBLIC_GET_PATHS = {
            "/api/knowledge/category/tree",
            "/api/knowledge/article/page",
            "/api/knowledge/article/*"
    };

    /**
     * 把白名单包装成 Spring Security 的 RequestMatcher。
     * 不使用 requestMatchers(PUBLIC_PATHS) 的字符串重载：它在 Spring Security 7 下
     * 和 hutool 的通配匹配语义不一致，实测会让白名单接口全部返回 403。
     */
    private static final RequestMatcher PUBLIC_PATH_MATCHER = SecurityConfig::isPublicPATH;


    /**
     * 是否是完全公开路径（不看请求方法）。
     */
    public static Boolean isPublicPATH(String requestUrl) {
        return matchAny(PUBLIC_PATHS, requestUrl);
    }

    /**
     * 是否为可匿名访问的请求：完全公开的路径，或者只读的知识库 GET 接口。
     */
    public static boolean isPublicPATH(HttpServletRequest request) {
        String requestUrl = request.getRequestURI();
        if (matchAny(PUBLIC_PATHS, requestUrl)) {
            return true;
        }
        return "GET".equalsIgnoreCase(request.getMethod()) && matchAny(PUBLIC_GET_PATHS, requestUrl);
    }

    private static boolean matchAny(String[] patterns, String requestUrl) {
        if (requestUrl == null) {
            return false;
        }
        for (String pattern : patterns) {
            if (antPathMatcher.match(pattern, requestUrl)) {
                return true;
            }
        }
        return false;
    }

    @Bean
    public JwtAuthticationFiter jwtAuthticationFiter() {
        return new JwtAuthticationFiter();
    }


    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                // 禁用CSRF保护（前后端分离API无需CSRF）
                .csrf(AbstractHttpConfigurer::disable)

                // 配置会话管理为无状态（JWT模式使用）
                .sessionManagement(sessionManagement ->
                        sessionManagement.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                ) // 这里必须闭合sessionManagement的配置块，回到HttpSecurity主链路

                // 配置请求授权规则（和csrf、sessionManagement同级）
                .authorizeHttpRequests(auth -> auth
                        // 错误页转发（/error）必须放行：
                        // 否则接口返回 400/405/500 时，容器内部的错误转发会被当成未授权请求，
                        // 最终统一变成 403 空响应，前端根本看不到真正的错误原因。
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        // 公开路径放行（与 JWT 过滤器共用同一份白名单判断）
                        .requestMatchers(PUBLIC_PATH_MATCHER).permitAll()
                        // 其余所有请求都需要认证
                        .anyRequest().authenticated()
                )
        //添加JWT认证过滤器
                  .addFilterBefore(jwtAuthticationFiter(), UsernamePasswordAuthenticationFilter.class);



        return http.build();
    }
}
