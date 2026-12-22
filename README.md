# TP 31 : Microservices Spring Boot avec RabbitMQ (messagerie JSON + persistance MySQL)

Deux mini-projets montrent la **communication asynchrone** entre microservices via **RabbitMQ** (protocole AMQP) :

| | Mini-projet 1 : messagerie JSON | Mini-projet 2 : messagerie + MySQL |
|---|---|---|
| Producer | `mp1-spring-rabbitmq-producer`, port **8123**, `POST /publish` | `mp2-messaging-producer`, port **8082**, `POST /api/produce` |
| Exchange | `2ite_micro_message_exchange` (**topic**) | `user.exchange` (**direct**, durable) |
| Routing key | `message_routingKey` | `user.routingkey` |
| Queue | `2ite_micro_message_queue` | `user.queue` (durable) |
| Consumer | `mp1-spring-rabbitmq-consumer`, port 8223 : affiche le message | `mp2-messaging-consumer`, port **8090** : l'enregistre dans MySQL `testdb.user` |
| Objet échangé | `CustomMessage { messageId, message, messageDate }` | `User { userId, userName }` |

```
Mini-projet 1 :  POST /publish ──► Producer (8123) ──JSON──► [2ite_micro_message_exchange] ──message_routingKey──► [2ite_micro_message_queue] ──► Consumer ──► console
Mini-projet 2 :  POST /api/produce ──► Producer (8082) ──JSON──► [user.exchange] ──user.routingkey──► [user.queue] ──► Consumer ──► MySQL testdb.user
```

**Environnement utilisé :**
- Spring Boot **3.5.6** (Spring AMQP 3.2.7, Hibernate 6.6), Java 21 ;
- RabbitMQ **3.13.7** (Docker `rabbitmq:3.13-management`) ;
- MySQL/MariaDB de **XAMPP** avec phpMyAdmin.

## Structure

```
tp31_rabbitmq/
├── pom.xml                              # POM parent (agrégateur des 4 modules)
├── mp1-spring-rabbitmq-producer/        # MQConfig, CustomMessage, MessagePublisher (REST)
├── mp1-spring-rabbitmq-consumer/        # MQConfig, CustomMessage, MessageListener (@RabbitListener)
├── mp2-messaging-producer/              # config/RabbitMQConfig, domain/User, service/ProducerService, controller/ProducerController
├── mp2-messaging-consumer/              # config/RabbitMQConfig, domain/User (@Entity), repository/UserRepository, service/ConsumerService
└── screenshots/
```

## Lancement

```powershell
# 1. RabbitMQ (AMQP 5672 + interface web 15672, guest/guest)
docker run -d --name rabbitmq -p 5672:5672 -p 15672:15672 rabbitmq:3.13-management
# 2. MySQL : démarrer MySQL dans XAMPP (root sans mot de passe). La base testdb est créée automatiquement.
# 3. Les 4 applications : depuis IntelliJ (Services → Spring Boot → ▶), ou en Maven, par exemple :
mvn -f mp1-spring-rabbitmq-consumer\pom.xml spring-boot:run
```

Il est conseillé de démarrer les **consumers avant les producers** dans le mini-projet 2, car c'est le consumer qui déclare `user.exchange`, `user.queue` et le binding. Si le producer publie avant, l'exchange n'existe pas encore.

---

## Mini-projet 1 : Producer → RabbitMQ → Consumer (JSON)

### Configuration commune (`MQConfig`, identique des deux côtés)
```java
@Bean public Queue queue()                { return new Queue(QUEUE); }
@Bean public TopicExchange exchange()     { return new TopicExchange(EXCHANGE); }
@Bean public Binding binding(Queue q, TopicExchange e) { return BindingBuilder.bind(q).to(e).with(ROUTING_KEY); }
@Bean public MessageConverter messageConverter() { return new Jackson2JsonMessageConverter(); }
```
Les beans `Queue`, `Exchange` et `Binding` sont **déclarés automatiquement** dans RabbitMQ (par `RabbitAdmin`) à la première connexion. Le `Jackson2JsonMessageConverter` sérialise les objets Java en **JSON**.

### Producer : `POST /publish`
```java
message.setMessageId(UUID.randomUUID().toString());
message.setMessageDate(new Date());
template.convertAndSend(MQConfig.EXCHANGE, MQConfig.ROUTING_KEY, message);
return "Message Published";
```

### Consumer
```java
@RabbitListener(queues = MQConfig.QUEUE)
public void listener(CustomMessage message) { System.out.println(message); }
```

### Résultats
Test de `POST http://localhost:8123/publish` avec le body `{"message": "..."}`. La réponse est **Message Published** :

![test publish](screenshots/01-test-publish-mp1.jpg)

Exchanges créés dynamiquement : `2ite_micro_message_exchange` (topic) et `user.exchange` (direct) :

![exchanges](screenshots/02-rabbitmq-exchanges.jpg)

Binding `2ite_micro_message_exchange` → `2ite_micro_message_queue` avec la routing key `message_routingKey` :

![binding mp1](screenshots/03-exchange-2ite-binding.jpg)

Logs du consumer : chaque `CustomMessage(...)` reçu s'affiche, avec `messageId` et `messageDate` remplis par le producer. Le premier message avait été publié **avant** le démarrage du consumer. Il a attendu dans la queue, puis a été consommé dès le démarrage : c'est tout l'intérêt de la messagerie asynchrone.

![logs consumer mp1](screenshots/04-logs-consumer-mp1.png)

---

## Mini-projet 2 : Producer → RabbitMQ → Consumer + MySQL

### Producer (`application.yml`)
```yaml
spring:
  rabbitmq: { host: localhost, port: 5672, username: guest, password: guest,
              exchange: user.exchange, routingkey: user.routingkey }
server:
  port: 8082
```
Le port 8082 remplace le 8081 de l'énoncé, déjà utilisé par Jenkins (TP30).

- `RabbitMQConfig` : `CachingConnectionFactory(host, port)` explicite, convertisseur JSON et `RabbitTemplate`.
- `ProducerService.sendMessage(user)` : `rabbitTemplate.convertAndSend(exchange, routingkey, user)`.
- `ProducerController` : `POST /api/produce` renvoie `user sent: User(...)`.

### Consumer (`application.yml`)
```yaml
spring:
  rabbitmq: { ..., exchange: user.exchange, queue: user.queue, routingkey: user.routingkey }
  datasource:
    url: jdbc:mysql://localhost:3306/testdb?useSSL=false&serverTimezone=UTC&createDatabaseIfNotExist=true
    username: root
    password:
  jpa:
    hibernate:
      ddl-auto: update        # crée la table user automatiquement
server:
  port: 8090
```
Le port 8090 remplace le 8080, occupé sur la machine.

```java
@Bean Queue queue()       { return new Queue(queue, true); }                                         // durable
@Bean Exchange myExchange() { return ExchangeBuilder.directExchange(exchange).durable(true).build(); }
@Bean Binding binding()   { return BindingBuilder.bind(queue()).to(myExchange()).with(routingKey).noargs(); }

@RabbitListener(queues = "${spring.rabbitmq.queue}")
public void receivedMessage(User user) {
    User saved = userRepository.save(user);      // INSERT dans testdb.user
    logger.info("persisted " + saved);
    logger.info("User recieved: " + user);
}
```
Côté consumer, `User` est une **entité JPA** (`@Entity @Table(name="user")`, avec un `id` auto-incrémenté). Côté producer, c'est un simple objet transmis en JSON. Les deux classes ont des packages différents : c'est le **JSON** qui fait le lien entre elles, pas une classe Java partagée.

### Résultats
4 utilisateurs envoyés par `POST http://localhost:8082/api/produce` :

![test api produce](screenshots/05-test-api-produce-mp2.jpg)

Exchange `user.exchange` (direct, durable) lié à `user.queue` avec la routing key `user.routingkey` :

![binding mp2](screenshots/06-exchange-user-binding.jpg)

Logs du consumer : on voit, pour chaque message, `Hibernate: insert into user ...`, puis `persisted User(id=…)` et `User recieved: User(...)` :

![logs consumer mp2](screenshots/07-logs-consumer-mp2-mysql.png)

Les queues sont vides (Ready = 0) : tous les messages ont été consommés. Les 4 connexions AMQP correspondent aux 4 microservices :

![queues](screenshots/08-rabbitmq-queues.jpg)
![connections](screenshots/09-rabbitmq-connections.jpg)

Table `testdb.user` dans phpMyAdmin, avec les **4 lignes insérées** par le consumer :

![mysql](screenshots/10-phpmyadmin-table-user.jpg)

---

## Problèmes rencontrés et solutions

| Problème | Cause | Solution |
|---|---|---|
| `JacksonJsonMessageConverter` introuvable (code de l'énoncé) | cette classe n'existe qu'à partir de Spring AMQP 4 (Spring Boot 4) | utiliser `Jackson2JsonMessageConverter` (Spring Boot 3.5) |
| `javax.persistence` introuvable | Spring Boot 3 utilise Jakarta EE | `import jakarta.persistence.*` |
| Consumers : `NoClassDefFoundError: com/fasterxml/jackson/databind/json/JsonMapper` | les consumers n'ont pas `spring-boot-starter-web`, qui apporte Jackson aux producers | ajouter la dépendance `com.fasterxml.jackson.core:jackson-databind` |
| `Could not find or load main class ...ConsumerApplication` (IntelliJ) | module pas recompilé après la modification du `pom.xml` | Reload Maven + Rebuild, ou `mvn -f <module>/pom.xml spring-boot:run` |
| `docker run rabbitmq:3-management` : `failed to fetch anonymous token ... EOF` | Docker Hub injoignable | réutiliser l'image locale `rabbitmq:3.13-management` |
| Ports 8081 et 8080 occupés | Jenkins (TP30) et un autre conteneur | producer MP2 sur **8082**, consumer MP2 sur **8090** |
| 15672 ou 5672 ? | 15672 = interface web, 5672 = protocole AMQP | les applications utilisent **5672** |

---

## Résumé pour le QCM
- **RabbitMQ** est un *message broker* qui implémente **AMQP**. Le port **5672** sert au protocole, le port **15672** à l'interface web (plugin management, `guest/guest` en local).
- **Producer → Exchange → (binding + routing key) → Queue → Consumer** : le producer n'envoie **jamais directement à une queue**. Il publie dans un **exchange**, qui route le message vers les queues liées.
- **Types d'exchange :**
  - **direct** : la routing key doit être *exactement égale* à la binding key (MP2) ;
  - **topic** : correspondance par motifs, avec `*` pour un mot et `#` pour zéro ou plusieurs mots (MP1) ;
  - **fanout** : diffusion à toutes les queues liées, sans tenir compte de la clé ;
  - **headers** : routage sur les en-têtes du message.
- **Binding** : la règle qui relie un exchange à une queue avec une clé.
- **Durable** : l'exchange ou la queue survit à un redémarrage du broker. `new Queue(name, true)` crée une queue durable, `.durable(true)` un exchange durable.
- **Spring AMQP** :
  - `RabbitTemplate.convertAndSend(exchange, routingKey, objet)` publie un message ;
  - `@RabbitListener(queues = "...")` consomme ;
  - les beans `Queue`, `Exchange` et `Binding` sont **déclarés automatiquement** au démarrage ;
  - `CachingConnectionFactory` gère la connexion.
- **`Jackson2JsonMessageConverter`** convertit l'objet Java en **JSON** (`content_type: application/json`) et inversement. Il doit être configuré des deux côtés. Sans lui, Spring utilise la sérialisation Java, et la classe doit alors être `Serializable` et **identique** (même package) des deux côtés.
- **Découplage et asynchronisme** : un message publié pendant que le consumer est arrêté **reste dans la queue** et sera consommé à son redémarrage. C'est démontré dans le MP1.
- **Persistance (MP2)** :
  - Spring Data JPA : `JpaRepository<User, Long>` et `save()` ;
  - `ddl-auto=update` crée ou met à jour la table ;
  - `@GeneratedValue(strategy = IDENTITY)` utilise l'auto-incrément MySQL.
- **`@Value("${...}")`** injecte des valeurs depuis `application.yml` (host, port, exchange, queue, routing key).
- **Différence avec REST :** REST est **synchrone** (l'appelant attend la réponse). La messagerie est **asynchrone** : le producer répond tout de suite, et le traitement se fait plus tard côté consumer.

Auteur : Abderrahman Ghazouani – Architecture Microservices, TP 31.
