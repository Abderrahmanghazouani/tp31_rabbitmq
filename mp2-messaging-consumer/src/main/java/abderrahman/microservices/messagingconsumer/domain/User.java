package abderrahman.microservices.messagingconsumer.domain;

import jakarta.persistence.*;   // Spring Boot 3 : jakarta.persistence (et non plus javax.persistence)
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
@ToString
@Entity
@Table(name = "user")
public class User implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;          // clé technique générée par MySQL

    private String userId;    // reçus dans le JSON
    private String userName;
}
