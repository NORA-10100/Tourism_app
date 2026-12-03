package com.example.kakeibo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.context.annotation.ComponentScan;

// メモ: 独自のログイン処理を使うため、Springの仮ユーザー設定は読み込みません。
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@ComponentScan(basePackages = {"com.example.kakeibo", "com.example.currency"})
@EntityScan(basePackages = {"com.example.kakeibo", "com.example.currency"})
@EnableJpaRepositories(basePackages = {"com.example.kakeibo", "com.example.currency"})
// メモ: このクラスから家計簿アプリを起動します。
public class KakeiboApplication {

	// メモ: Spring Boot を起動するための最初の処理です。
	public static void main(String[] args) {
		SpringApplication.run(KakeiboApplication.class, args);
	}

}
