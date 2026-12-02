package io.github.inhyeokjo.ppapilog.application.impl;

import java.time.LocalDateTime;


import io.github.inhyeokjo.ppapilog.application.ApiAccessLogService;
import io.github.inhyeokjo.ppapilog.domain.ApiAccessLog;
import io.github.inhyeokjo.ppapilog.domain.ApiAccessLogLevel;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

public class NoApiAccessLogService implements ApiAccessLogService {
	@Override
	public boolean isAdapted(ApiAccessLogLevel apiAccessLogLevel) {
		return ApiAccessLogLevel.NONE == apiAccessLogLevel;
	}

	@Override
	public ApiAccessLog saveApiAccessLog(HttpServletRequest request, HttpServletResponse response, LocalDateTime requestTime, boolean isRest) {
		return ApiAccessLog.emptyApiAccessLog();
	}

}
