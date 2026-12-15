package com.dushiyineng.command;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 自测结果的统一收集点。
 *
 * <p>绝大多数自测是异步的（要等若干 tick 才知道结果），只能往日志里写"通过/失败"，
 * 汇总命令读不到。这里让每个异步点在出结论时顺手记一笔，`/dsh selftest all`
 * 才有办法等它、并对全量给出一张表。
 */
public final class SelfTestResults {
	private static final Map<String, Boolean> RESULTS = new LinkedHashMap<>();

	private SelfTestResults() {
	}

	public static void record(String name, boolean pass) {
		RESULTS.put(name, pass);
	}

	public static boolean has(String name) {
		return RESULTS.containsKey(name);
	}

	public static boolean passed(String name) {
		return Boolean.TRUE.equals(RESULTS.get(name));
	}

	public static void clear() {
		RESULTS.clear();
	}

	public static Map<String, Boolean> snapshot() {
		return Map.copyOf(RESULTS);
	}

	public static int size() {
		return RESULTS.size();
	}
}
