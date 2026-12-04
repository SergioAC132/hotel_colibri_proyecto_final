package com.hotel_colibri.api_rest;

import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class ApiRestApplication {

	public static void main(String[] args) {
		System.setProperty("HOTEL_ROOT", raizProyecto().toString());
		SpringApplication.run(ApiRestApplication.class, args);
	}

	/**
	 * Raiz del proyecto para ubicar los logs, sin importar si la API se arranca
	 * desde la raiz (VS Code) o desde api/ (mvnw spring-boot:run). La raiz es la
	 * carpeta que contiene api/ y soap/.
	 */
	static Path raizProyecto() {
		Path cwd = Path.of("").toAbsolutePath();
		if (esRaiz(cwd)) {
			return cwd;
		}
		Path padre = cwd.getParent();
		if (padre != null && esRaiz(padre)) {
			return padre;
		}
		return cwd;
	}

	private static boolean esRaiz(Path dir) {
		return Files.isDirectory(dir.resolve("api")) && Files.isDirectory(dir.resolve("soap"));
	}

}
