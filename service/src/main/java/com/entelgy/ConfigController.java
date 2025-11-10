package com.entelgy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
public class ConfigController {

    private static final Logger log = LoggerFactory.getLogger(ConfigController.class);

    // Estas propiedades vendrán del ConfigMap de Kubernetes
    @Value("${app.name}")
    private String appName;

    @Value("${app.version}")
    private String appVersion;

    @Value("${database.host}")
    private String databaseHost;

    @Value("${database.port}")
    private String databasePort;

    // Esto viene del Secret
    @Value("${database.username}")
    private String databaseUsername;

    public ConfigController() {
        log.info("ConfigController creado");
    }

    @GetMapping("/config")
    public Map<String, String> getConfig() {
        log.info("Solicitando configuración");

        Map<String, String> config = new HashMap<>();
        config.put("appName", appName);
        config.put("appVersion", appVersion);
        config.put("databaseHost", databaseHost);
        config.put("databasePort", databasePort);
        config.put("databaseUsername", databaseUsername);

        return config;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP", "app", appName);
    }

}
