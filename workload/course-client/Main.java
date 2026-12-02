package org.example;

import org.jsoup.Jsoup;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.*;

/**
 *
 * This code snippet facilitates the testing of a search query.
 * It can be bundled, requiring only a baseUrl as a parameter for the JAR file.
 * Additional parameters, such as the initial number of threads or the initial sleep time,
 * can be promoted as args.
 * By default, a new thread is generated every minute, and the sleep time is minimized.
 */

public class Main {
	private static final List<String> words = loadWords();
	private static final List<Integer> latencies = new ArrayList<>();
	private static long sleepTime = 100;
	private static int threads = 1;
	private static String baseUrl = "http://10.22.147.148:80";
	private static int exceptions;
	private static int threadCount = 0;

	private static List<String> loadWords() {
		try {
			InputStream resourceAsStream = Main.class.getResourceAsStream("/words.txt");
			return Arrays.asList(new String(resourceAsStream.readAllBytes()).split("\n"));
		} catch (IOException e) {
			System.err.println(e.getMessage());
			return Collections.emptyList();
		}
	}

	public static void main(String[] args) {
		baseUrl = args.length > 0 ? args[0] : baseUrl;
		for (int i = 0; i < threads; i++) createThread();
		new Timer().schedule(task(), 60000, 60000);
	}

	private static TimerTask task() {
		return new TimerTask() {
			@Override
			public void run() {
				reportData(new ArrayList<>(Main.latencies));
				resetData();
				increaseSpeed();
			}

			private void reportData(List<Integer> latencies) {
				String sep = " | ";
				System.out.println(String.join(sep,
						Instant.now() + "",
						"Requests: " + latencies.size(),
						"AVG response time: " + latencies.stream().mapToInt(i -> i).average().orElse(0) + " ms",
						"Exceptions: " + exceptions,
						"Threads: " + threadCount,
						"Sleep time: " + sleepTime + " ms"));
			}

			private void increaseSpeed() {
				if (threadCount < 8) createThread();
				else if (sleepTime > 2) sleepTime /= 2;
			}

			private void resetData() {
				synchronized (Main.latencies) {
					Main.latencies.clear();
					exceptions = 0;
				}
			}
		};
	}

	private static void createThread() {
		new Thread(() -> {
			threadCount++;
			while (true) {
				try {
					doQuery();
					Thread.sleep(sleepTime);
				} catch (InterruptedException e) {
					throw new RuntimeException(e);
				}
			}
		}).start();
	}

	private static void doQuery() {
		try {
			long start = System.currentTimeMillis();
			Jsoup.connect(baseUrl + "/documents/" + words()).ignoreContentType(true).get();
			long stop = System.currentTimeMillis();
			synchronized (latencies) {
				latencies.add((int) (stop - start));
			}
		} catch (Exception e) {
			System.err.println(e.getMessage());
			exceptions++;
		}
	}

	private static String words() {
		int count = new Random().nextInt(2) + 1;
		StringBuilder result = new StringBuilder(words.get(new Random().nextInt(words.size())));
		for (int i = 1; i < count; i++) result.append("+").append(words.get(new Random().nextInt(words.size())));
		return result.toString();
	}
}