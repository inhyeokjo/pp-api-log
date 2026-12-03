package io.github.inhyeokjo.ppapilog.config;

import static io.github.inhyeokjo.ppapilog.support.HttpServletUtils.*;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import io.github.inhyeokjo.ppapilog.application.ApiAccessLogService;
import io.github.inhyeokjo.ppapilog.application.ApiAccessLogServiceFactory;
import io.github.inhyeokjo.ppapilog.domain.LogContext;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@RequiredArgsConstructor
@Slf4j
public class ApiAccessLogFilter extends OncePerRequestFilter {

	private final RequestMappingHandlerMapping requestMappingHandlerMapping;
	private final ApiAccessLogServiceFactory apiAccessLogServiceFactory;
	private final List<String> excludePathPrefixes;

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {

		// 로깅을 진행하지 않을 URI에 대해서는 필터 넘어가도록 처리
		String uri = request.getRequestURI();
		if (excludePathPrefixes.stream().anyMatch(uri::startsWith)) {
			filterChain.doFilter(request, response);
			return;
		}

		// ContentCachingResponseWrapper으로 감싸야 하는 경우 감싸는 로직
		Object handler = findHandlerMethod(request);
		ApiAccessLogStrategy apiAccessLogStrategy = ApiAccessLogStrategy.getNoneStrategy();
		if (handler != null) {
			apiAccessLogStrategy = ApiAccessLogStrategy.of(handler);
			if (apiAccessLogStrategy.needWrap()) {
				request = wrapRequest(request);
				response = wrapResponse(response);
			}
		}

		LocalDateTime requestTime = LocalDateTime.now();

		try {
			filterChain.doFilter(request, response);
			// 응답 바디 캐시는 unwrap 시 비워지므로 저장을 먼저 한다
			saveApiAccessLog(request, response, requestTime, apiAccessLogStrategy);
		} finally {
			// 요청 처리나 로그 저장이 실패해도 응답 바디는 클라이언트에게 전달하고, 스레드 로컬은 반드시 비운다
			try {
				unwrap(response);
			} finally {
				LogContext.clear();
			}
		}
	}

	/**
	 * 로그 저장 실패(DB 장애 등)가 사용자 요청의 실패로 이어지지 않도록 예외를 삼키고 경고만 남긴다.
	 */
	private void saveApiAccessLog(HttpServletRequest request, HttpServletResponse response, LocalDateTime requestTime,
		ApiAccessLogStrategy apiAccessLogStrategy) {
		try {
			ApiAccessLogService apiAccessLogService = apiAccessLogServiceFactory.of(apiAccessLogStrategy.getFinalLogLevel(response));
			apiAccessLogService.saveApiAccessLog(request, response, requestTime, apiAccessLogStrategy.isRest);
		} catch (RuntimeException e) {
			log.error("Failed to save API access log. request method : {}, request uri : {}", request.getMethod(), request.getRequestURI(), e);
		}
	}

	private Object findHandlerMethod(HttpServletRequest request) {
		Object handler;
		try {
			handler = requestMappingHandlerMapping.getHandler(request).getHandler();
		} catch (Exception e) {
			log.warn("Cannot Find Handler Method of request. request method : {}, request uri : {}", request.getMethod(), request.getRequestURI());
			return null;
		}
		return handler;
	}
}
