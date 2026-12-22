package abderrahman.microservices.messaging.domain;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.io.Serializable;

// Simple objet (DTO) envoyé en JSON dans RabbitMQ : pas d'@Entity côté Producer.
@Data
@AllArgsConstructor
@NoArgsConstructor
@ToString
public class User implements Serializable {
    private String userId;
    private String userName;
}
