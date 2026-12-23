# Mobile Money Backend

Backend de microservices pour une plateforme de **mobile money** : gestion des comptes utilisateurs, authentification JWT, portefeuilles électroniques, transactions, frais et commissions d'agents.

Projet construit avec **Java 21**, **Spring Boot 3.2.0** et **Spring Cloud 2023.0.0**.

---

## 1. Vue d'ensemble

| Élément | Choix technique |
|---|---|
| Langage | Java 21 |
| Framework | Spring Boot 3.2.0, Spring Cloud 2023.0.0 |
| Build | Maven (multi-modules) |
| Base de données | PostgreSQL 16 (base unique `mobile_money_db`) |
| Découverte de services | Eureka (`service-discovery`) |
| Passerelle API | Spring Cloud Gateway (`gateway-service`) |
| Sécurité | Spring Security + JWT (JJWT 0.12.6) |
| Appels inter-services | OpenFeign + Resilience4j (Circuit Breaker, Retry, Time Limiter) |
| Documentation API | SpringDoc OpenAPI / Swagger UI |
| Monitoring | Spring Boot Actuator + métriques Prometheus |
| Cache | Caffeine |
| Outils | Lombok, OpenCSV, Spring Mail |
| Conteneurisation | Docker Compose (PostgreSQL, pgAdmin, auth-service) |

---

## 2. Architecture

Le projet contient **5 microservices** indépendants, orchestrés par une passerelle et un annuaire de services.

```mermaid
flowchart TB
    Client["Client (web / mobile)"]

    subgraph Edge["Passerelle"]
        GW["gateway-service<br/>Spring Cloud Gateway<br/>port 8765"]
    end

    subgraph Discovery["Découverte"]
        EU["service-discovery<br/>Eureka Server<br/>port 8761"]
    end

    subgraph Services["Microservices métier"]
        AUTH["auth-service<br/>port 8080<br/>Auth, JWT, OTP, e-mail"]
        USER["user-service<br/>port 8081<br/>Profils & rôles"]
        WALLET["wallet-service<br/>port 8082<br/>Portefeuilles & transactions"]
    end

    PG[("PostgreSQL<br/>mobile_money_db<br/>port 5432")]

    Client -->|HTTP| GW
    GW -->|lb://auth-service| AUTH
    GW -->|lb://user-service| USER
    GW -->|lb://wallet-service| WALLET

    AUTH -.->|enregistrement| EU
    USER -.->|enregistrement| EU
    WALLET -.->|enregistrement| EU
    GW -.->|résolution des routes| EU

    USER -->|OpenFeign : validation du jeton| AUTH
    WALLET -->|OpenFeign : validation du jeton| AUTH
    WALLET -->|OpenFeign : profils, rôles, PIN| USER

    AUTH --> PG
    USER --> PG
    WALLET --> PG
```

### Rôle de chaque module

| Module | Port | Rôle |
|---|---|---|
| `service-discovery` | 8761 | Serveur Eureka. Les autres services s'y enregistrent et le gateway y résout les noms de services. |
| `gateway-service` | 8765 | Point d'entrée unique. Routage vers les services, CORS, pages de secours (`/fallback/auth`, `/fallback/user`). |
| `auth-service` | 8080 | Inscription (client, marchand, agent, admin), connexion, jetons JWT (accès + rafraîchissement), déconnexion, réinitialisation de mot de passe par OTP et e-mail. |
| `user-service` | 8081 | Profils utilisateurs et sous-types (`client`, `marchand`, `agent`, `admin`, `super_admin`), gestion des statuts, validation du code PIN, recherche paginée. |
| `wallet-service` | 8082 | Portefeuilles, solde, transfert, dépôt, retrait, paiement, calcul dynamique des frais, commissions d'agents, historique et export CSV, statistiques du tableau de bord. |

---

## 3. Flux principaux

### 3.1 Authentification

```mermaid
sequenceDiagram
    autonumber
    participant C as Client
    participant G as gateway-service
    participant A as auth-service
    participant DB as PostgreSQL

    C->>G: POST /auth/api/auth/v1/login
    G->>A: POST /api/auth/v1/login (StripPrefix=1)
    A->>DB: Vérifie téléphone/identifiant et mot de passe
    DB-->>A: Utilisateur
    A-->>C: accessToken + refreshToken

    C->>G: Requête protégée (Bearer accessToken)
    G->>G: Route vers user-service ou wallet-service
    G->>DB: (via le service cible)
    Note over G,DB: Le service cible valide le JWT<br/>et peut appeler /validate-token sur auth-service
```

### 3.2 Transfert d'argent (wallet-service)

```mermaid
sequenceDiagram
    autonumber
    participant C as Client
    participant G as gateway-service
    participant W as wallet-service
    participant U as user-service
    participant A as auth-service
    participant DB as PostgreSQL

    C->>G: POST /wallets/api/v1/transactions/transfer
    G->>W: POST /api/v1/transactions/transfer (StripPrefix=1)
    W->>A: Vérifie le jeton (Feign + Circuit Breaker)
    A-->>W: Jeton valide
    W->>U: Profil du destinataire (Feign + Circuit Breaker)
    U-->>W: Profil
    W->>W: Calcule les frais (FeeCalculationService)
    W->>DB: Débite / crédite les wallets et enregistre la transaction
    W->>U: Valide le PIN de l'expéditeur (Feign)
    U-->>W: PIN valide
    W-->>C: Réponse de la transaction
```

Si un service externe ne répond pas, le **Circuit Breaker** (Resilience4j) renvoie une réponse de secours, et le gateway possède aussi des routes de secours.

---

## 4. Routage du gateway

```mermaid
flowchart LR
    C[Client] --> G[gateway-service :8765]

    G -->|"/auth/** (retire /auth)"| A[auth-service :8080]
    G -->|"/api/v1/admin/users/**,<br/>/api/v1/users/**,<br/>/api/v1/me,<br/>/api/v1/public/users/**"| U[user-service :8081]
    G -->|"/users/** (retire /users)"| U
    G -->|"/wallets/api/v1/** (retire /wallets)"| W[wallet-service :8082]
    G -->|"/wallets/v3/api-docs/**,<br/>/wallets/swagger-ui/**"| W

    G -->|"/fallback/auth, /fallback/user"| F[FallbackController]
```

| Route | Cible | Préfixe retiré |
|---|---|---|
| `/auth/**` | `lb://auth-service` | `/auth` |
| `/api/v1/me`, `/api/v1/users/**`, `/api/v1/admin/users/**`, `/api/v1/public/users/**` | `lb://user-service` | aucun |
| `/users/**` | `lb://user-service` | `/users` |
| `/wallets/api/v1/**` | `lb://wallet-service` | `/wallets` |
| `/wallets/v3/api-docs/**`, `/wallets/swagger-ui/**`, `/wallets/webjars/**` | `lb://wallet-service` | `/wallets` |
| `/fallback/auth`, `/fallback/user` | page de secours du gateway | aucun |

---

## 5. Modèle de données

Les trois services métier partagent la base PostgreSQL `mobile_money_db`. Chaque service gère ses propres tables.

```mermaid
erDiagram
    USERS ||--o| CLIENTS : "est un"
    USERS ||--o| MARCHANDS : "est un"
    USERS ||--o| AGENTS : "est un"
    USERS ||--o| ADMINS : "est un"
    USERS ||--o| SUPER_ADMINS : "est un"

    USERS {
        bigint id_user PK
        varchar phone UK
        varchar username UK
        varchar email UK
        varchar role
        varchar pin_hash
        boolean is_active
        timestamp created_at
        timestamp updated_at
    }
    CLIENTS {
        bigint id_client PK
        varchar code_client UK
    }
    MARCHANDS {
        bigint id_marchand PK
        varchar code_marchand UK
        varchar business_name
    }
    AGENTS {
        bigint id_agent PK
        varchar code_agent UK
        varchar location
        numeric total_commission_earned
        varchar status
    }
    ADMINS {
        bigint id_admin PK
        varchar region
        varchar zone
    }
    SUPER_ADMINS {
        bigint id_super_admin PK
        boolean global_access
    }

    USERS ||--o| WALLETS : possède
    WALLETS ||--o{ TRANSACTIONS : "émet / reçoit"
    TRANSACTIONS ||--o| COMMISSIONS_AGENTS : génère
    TRANSACTIONS ||--o| PLATEFORM_EARNINGS : génère
    FRAIS_CONFIGURATIONS ||--o{ TRANSACTIONS : "s'applique à"

    WALLETS {
        bigint id_user PK, FK
        numeric solde
        timestamp created_at
        timestamp updated_at
    }
    TRANSACTIONS {
        bigint id_transaction PK
        bigint id_sender
        bigint id_receiver
        varchar type
        numeric montant
        numeric frais
        numeric commission_agent
        numeric part_plateforme
        timestamp date
        varchar status
        bigint id_agent_implique
        varchar description
    }
    COMMISSIONS_AGENTS {
        bigint id PK
        bigint id_agent
        bigint id_transaction
        numeric montant
    }
    PLATEFORM_EARNINGS {
        bigint id PK
        bigint id_transaction
        numeric montant
    }
    FRAIS_CONFIGURATIONS {
        bigint id_frais PK
        varchar type_frais
        numeric montant
    }
```

### Tables par service

| Service | Tables |
|---|---|
| `auth-service` | `users` (compte), `refresh_tokens`, `password_reset_otp` |
| `user-service` | `users`, `clients`, `marchands`, `agents`, `admins`, `super_admins` |
| `wallet-service` | `wallets`, `transactions`, `commissions_agents`, `frais_configurations`, `plateform_earnings` |

### Rôles utilisateurs

- `client` : possède un portefeuille, envoie et reçoit de l'argent.
- `marchand` : compte marchand (paiement, encaissement).
- `agent` : point de service, gagne des commissions.
- `admin` : administre une région ou une zone.
- `super_admin` : accès global.

---

## 6. Sécurité

```mermaid
flowchart LR
    C[Client] -->|"Authorization: Bearer &lt;jwt&gt;"| G[gateway-service]
    G --> S[Service cible]
    S --> F{Filtre JWT}
    F -->|Jeton valide| R[Contrôleur]
    F -->|Jeton invalide| X[401 / 403]
    R --> DB[(PostgreSQL)]
```

- **JWT** : `auth-service` émet un jeton d'accès et un jeton de rafraîchissement. Les services `user-service` et `wallet-service` valident le jeton (filtre `JwtAuthenticationFilter`, `JwtUtil` et appel Feign `/validate-token`).
- **Mots de passe** : hachés avec `spring-security-crypto`.
- **PIN** : stocké sous forme de hachage et vérifié par `user-service` (`POST /api/v1/public/users/{userId}/validate-pin`).
- **Rôles** : chaque contrôleur applique des règles d'accès (`@PreAuthorize`, `SecurityConfig`).
- **Réinitialisation** : code OTP envoyé par e-mail, valable 10 minutes.
- **Rate limiting** : filtre `RateLimitFilter` dans `wallet-service`.

> ⚠️ Les fichiers `application.yml` / `application.yaml` contiennent actuellement des mots de passe et une clé JWT de développement. À remplacer par des variables d'environnement ou un gestionnaire de secrets avant la production.

---

## 7. Résilience et performance

- **OpenFeign** : appels déclaratifs entre services (`user-service`, `wallet-service` → `auth-service` ; `wallet-service` → `user-service`).
- **Resilience4j** : Circuit Breaker, Retry et Time Limiter avec méthodes de secours (fallback). Exemple : circuit `userService` (seuil 50 %, fenêtre de 20 appels, ouverture 30 s).
- **Cache Caffeine** : cache mémoire de `wallet-service` (`maximumSize=500`, expiration 10 min).
- **Actuator / Prometheus** : points de contrôle `/actuator/health`, `/actuator/metrics`, `/actuator/prometheus`, `/actuator/circuitbreakers`.
- **Logs structurés** : identifiant de trace dans les lignes de log.

---

## 8. Endpoints principaux

### auth-service — préfixe `/api/auth/v1` (via gateway : `/auth/api/auth/v1`)

| Méthode | Chemin | Rôle |
|---|---|---|
| POST | `/register/client-marchand` | Inscrire un client ou un marchand |
| POST | `/register/agent` | Inscrire un agent |
| POST | `/register/admin` | Inscrire un admin |
| POST | `/login` | Connexion, renvoie les jetons |
| POST | `/token/refresh` | Rafraîchir le jeton d'accès |
| POST | `/logout` | Déconnexion |
| POST | `/password-reset/request` | Demander un code OTP |
| POST | `/password-reset/verify` | Vérifier le code OTP |
| POST | `/password-reset/confirm` | Changer le mot de passe |
| POST | `/validate-token` | Valider un jeton (appel interne) |

### user-service — préfixe `/api/v1`

| Méthode | Chemin | Rôle |
|---|---|---|
| GET | `/me` | Profil de l'utilisateur connecté |
| PATCH | `/me` | Modifier son profil |
| GET | `/admin/users` | Lister les utilisateurs (admin) |
| GET | `/users/{userId}` | Détail d'un utilisateur |
| PATCH | `/users/{userId}/status` | Changer le statut d'un utilisateur |
| PATCH | `/agents/{agentId}/status` | Changer le statut d'un agent |
| GET | `/roles/{roleType}/code/{code}` | Chercher un rôle par code |
| GET | `/clients/code/{code}` | Chercher un client par code |
| GET | `/public/users/{userId}` | Profil public |
| POST | `/public/users/{userId}/validate-pin` | Vérifier le PIN |
| GET | `/health` | Santé du service |

### wallet-service — préfixe `/api/v1` (via gateway : `/wallets/api/v1`)

| Méthode | Chemin | Rôle |
|---|---|---|
| GET | `/wallets/me` | Mon portefeuille |
| GET | `/wallets/me/balance` | Mon solde |
| GET | `/wallets/me/commissions` | Mes commissions (agent) |
| POST | `/transactions/validate-receiver` | Vérifier le destinataire |
| POST | `/transactions/transfer` | Transfert |
| POST | `/transactions/deposit` | Dépôt |
| POST | `/transactions/withdrawal` | Retrait |
| POST | `/transactions/payment` | Paiement marchand |
| GET | `/transactions/history` | Historique des transactions |
| GET | `/transactions/{id}` | Détail d'une transaction |
| POST | `/fees/calculate` | Calculer des frais |
| GET / PUT | `/fees/universal[/{feeKey}]` | Lire / modifier les frais universels |
| GET | `/admin/transactions` | Transactions (admin) |
| GET | `/admin/transactions/export` | Export CSV des transactions |
| GET | `/admin/agents/{idAgent}/commissions` | Commissions d'un agent |
| POST | `/admin/agents/{idAgent}/commissions/pay` | Payer les commissions |
| GET | `/admin/agents/{idAgent}/commissions/export` | Export CSV des commissions |
| GET | `/admin/dashboard/stats` | Statistiques du tableau de bord |
| GET / PUT / POST | `/admin/fee-configurations` | Gérer les configurations de frais |

### Documentation interactive (Swagger UI)

- auth-service : `http://localhost:8080/swagger-ui.html`
- user-service : `http://localhost:8081/swagger-ui.html`
- wallet-service : `http://localhost:8082/swagger-ui.html` (ou via gateway : `http://localhost:8765/wallets/swagger-ui.html`)

---

## 9. Démarrage

### Prérequis

- Java 21
- Maven 3.9+
- PostgreSQL 16 (ou Docker)

### Ordre de démarrage

```mermaid
flowchart LR
    A["1. PostgreSQL<br/>(ou docker compose up -d postgres)"] --> B["2. service-discovery<br/>:8761"]
    B --> C["3. auth-service<br/>:8080"]
    C --> D["4. user-service<br/>:8081"]
    C --> E["5. wallet-service<br/>:8082"]
    D --> F["6. gateway-service<br/>:8765"]
    E --> F
```

### Commandes

```bash
# 1. Construire tous les modules
mvn clean compile

# 2. Compiler les tests
mvn test-compile

# 3. Lancer un service (exemple avec service-discovery)
cd service-discovery
mvn spring-boot:run
```

Répéter l'étape 3 pour `auth-service`, `user-service`, `wallet-service` puis `gateway-service`.

### Avec Docker Compose

Le fichier `docker-compose.yml` à la racine lance :

- `postgres` (PostgreSQL 16) sur le port 5432 ;
- `pgadmin` sur le port 8081 ;
- `auth-service` sur le port 8080.

```bash
docker compose up -d postgres pgadmin
# ou
docker compose up -d
```

---

## 10. Structure du projet

```text
mobile-money-backend/
├── pom.xml                     # POM parent (modules, versions Spring Boot / Cloud)
├── docker-compose.yml          # PostgreSQL, pgAdmin, auth-service
├── README.md
├── auth-service/               # Authentification, JWT, OTP e-mail (port 8080)
│   └── src/main/java/com/mobilemoney/authservice/
│       ├── aspect/ config/ controller/ dto/ entity/ repository/ service/
├── user-service/               # Profils, rôles, PIN (port 8081)
│   ├── src/main/java/com/mobilemoney/userservice/
│   │   ├── aspect/ client/ config/ controller/ dto/ entity/ repository/ service/
│   └── src/test/java/          # Tests unitaires et de composants (JUnit 5, Mockito)
├── wallet-service/             # Portefeuilles, transactions, frais (port 8082)
│   └── src/main/java/com/mobilemoney/walletservice/
│       ├── aspect/ client/ config/ controller/ dto/ entity/ repository/ service/ specification/
├── gateway-service/            # Passerelle API (port 8765)
│   └── src/main/java/com/mobilemoney/gateway/
│       ├── config/ fallbak/
└── service-discovery/          # Serveur Eureka (port 8761)
    └── src/main/java/com/mobilemoney/
```

---

## 11. Tests

- Les tests se trouvent dans `user-service/src/test/java` (JUnit 5, Mockito, Spring Boot Test, Spring Security Test).
- Les dépendances `spring-boot-starter-test` et `spring-security-test` sont déclarées dans `user-service/pom.xml`.

```bash
mvn test                # tous les tests
mvn -pl user-service test   # tests de user-service uniquement
```
