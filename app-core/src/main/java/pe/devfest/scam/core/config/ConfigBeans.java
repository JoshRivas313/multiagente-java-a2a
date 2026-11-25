package pe.devfest.scam.core.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * Respalda las interfaces de configuracion tipada con el {@code Environment} de Spring. Se conservan las interfaces (las usan el
 * coordinador, el gateway A2A y las pruebas, que las implementan a mano) y solo cambia de donde salen los valores.
 */
@Configuration
public class ConfigBeans {

    @Bean
    ScamConfig scamConfig(Environment env) {
        return new ScamConfig() {
            @Override
            public Storage storage() {
                return () -> env.getRequiredProperty("scam.storage.directory");
            }

            @Override
            public Limits limits() {
                return new Limits() {
                    @Override
                    public long maxFileBytes() {
                        return env.getRequiredProperty("scam.limits.max-file-bytes", Long.class);
                    }

                    @Override
                    public int maxTextChars() {
                        return env.getRequiredProperty("scam.limits.max-text-chars", Integer.class);
                    }
                };
            }

            @Override
            public Agents agents() {
                return new Agents() {
                    @Override
                    public String visualUrl() {
                        return env.getRequiredProperty("scam.agents.visual-url");
                    }

                    @Override
                    public String investigatorUrl() {
                        return env.getRequiredProperty("scam.agents.investigator-url");
                    }

                    @Override
                    public String auditorUrl() {
                        return env.getRequiredProperty("scam.agents.auditor-url");
                    }

                    @Override
                    public int taskTimeoutSeconds() {
                        return env.getRequiredProperty("scam.agents.task-timeout-seconds", Integer.class);
                    }

                    @Override
                    public int cardTimeoutSeconds() {
                        return env.getRequiredProperty("scam.agents.card-timeout-seconds", Integer.class);
                    }
                };
            }

            @Override
            public Orchestration orchestration() {
                return new Orchestration() {
                    @Override
                    public int maxRounds() {
                        return env.getRequiredProperty("scam.orchestration.max-rounds", Integer.class);
                    }

                    @Override
                    public int retries() {
                        return env.getRequiredProperty("scam.orchestration.retries", Integer.class);
                    }

                    @Override
                    public long backoffMillis() {
                        return env.getRequiredProperty("scam.orchestration.backoff-millis", Long.class);
                    }
                };
            }
        };
    }

    @Bean
    InvestigationConfig investigationConfig(Environment env) {
        return new InvestigationConfig() {
            @Override
            public boolean audit() {
                return env.getProperty("investigation.audit", Boolean.class, true);
            }

            @Override
            public String sources() {
                return env.getProperty("investigation.sources", "todas");
            }
        };
    }

    @Bean
    SoloConfig soloConfig(Environment env) {
        return new SoloConfig() {
            @Override
            public String baseUrl() {
                return env.getRequiredProperty("solo-analysis.base-url");
            }

            @Override
            public String modelId() {
                return env.getRequiredProperty("solo-analysis.model-id");
            }

            @Override
            public int timeoutSeconds() {
                return env.getRequiredProperty("solo-analysis.timeout-seconds", Integer.class);
            }
        };
    }
}
