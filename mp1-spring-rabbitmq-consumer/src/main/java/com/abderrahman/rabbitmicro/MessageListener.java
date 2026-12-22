package com.abderrahman.rabbitmicro;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class MessageListener {

    // Appelée automatiquement pour chaque message arrivé dans la queue.
    // Le JSON est reconverti en CustomMessage grâce au Jackson2JsonMessageConverter.
    @RabbitListener(queues = MQConfig.QUEUE)
    public void listener(CustomMessage message) {
        System.out.println(message);
    }
}
