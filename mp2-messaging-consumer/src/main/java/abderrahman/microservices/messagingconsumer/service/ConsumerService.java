package abderrahman.microservices.messagingconsumer.service;

import abderrahman.microservices.messagingconsumer.domain.User;
import abderrahman.microservices.messagingconsumer.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class ConsumerService {

    private final UserRepository userRepository;
    private static final Logger logger = LoggerFactory.getLogger(ConsumerService.class);

    @Autowired
    public ConsumerService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    // Consomme chaque User arrivé dans user.queue, puis le persiste dans MySQL
    @RabbitListener(queues = "${spring.rabbitmq.queue}")
    public void receivedMessage(User user) {
        User saved = userRepository.save(user);
        logger.info("persisted " + saved);
        logger.info("User recieved: " + user);
    }
}
