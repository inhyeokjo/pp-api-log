package io.github.inhyeokjo.ppapilog.application.impl;

import java.time.LocalDateTime;


import io.github.inhyeokjo.ppapilog.application.ApiAccessLogService;
import io.github.inhyeokjo.ppapilog.domain.ApiAccessLog;
import io.github.inhyeokjo.ppapilog.domain.ApiAccessLogLevel;
import io.github.inhyeokjo.ppapilog.domain.ApiAccessLogRepository;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class DetailApiAccessLogService implements ApiAccessLogService {

	private final ApiAccessLogRepository apiAccessLogRepository;

	@Override
	public boolean isAdapted(ApiAccessLogLevel apiAccessLogLevel) {
		return ApiAccessLogLevel.DETAIL == apiAccessLogLevel;
	}

	@Override
	@Transactional
	public ApiAccessLog saveApiAccessLog(HttpServletRequest request, HttpServletResponse response, LocalDateTime requestTime, boolean isRest) {
		ApiAccessLog apiAccessLog = ApiAccessLog.makeDetailApiAccessLog(request, response, requestTime, isRest);
		return apiAccessLogRepository.save(apiAccessLog);
	}
}
