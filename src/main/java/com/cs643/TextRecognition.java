package com.cs643;

import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.rekognition.RekognitionClient;
import software.amazon.awssdk.services.rekognition.model.*;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.*;
import java.io.FileWriter;
import java.io.IOException;
import java.util.List;

public class TextRecognition {

    private static final String QUEUE_URL = "https://sqs.us-east-1.amazonaws.com/590183718825/car-image-queue";

    private static final String BUCKET = "cs643-njit-project1";

    private static final float CONFIDENCE_THRESHOLD = 80.0f;

    private static final Region REGION = Region.US_EAST_1;

    public static void main(String[] args) {

        RekognitionClient rekognition = RekognitionClient.builder()
                .region(REGION)
                .build();

        SqsClient sqs = SqsClient.builder()
                .region(REGION)
                .build();

        System.out.println("Instance B - Text Recognition started.");
        System.out.println("Waiting for image indexes from SQS...");

        // This StringBuilder collects our final output
        StringBuilder output = new StringBuilder();

        // Keep polling the queue until we get the termination signal (-1)
        boolean keepRunning = true;

        while (keepRunning) {

            // Poll SQS for messages (long polling - waits up to 20 seconds for a message)
            ReceiveMessageRequest receiveRequest = ReceiveMessageRequest.builder()
                    .queueUrl(QUEUE_URL)
                    .maxNumberOfMessages(1)       // Process one at a time
                    .waitTimeSeconds(20)           // Long polling to avoid burning API calls
                    .build();

            ReceiveMessageResponse receiveResponse = sqs.receiveMessage(receiveRequest);
            List<Message> messages = receiveResponse.messages();

            // If no messages came back, just loop and try again
            if (messages.isEmpty()) {
                System.out.println("  No messages yet, polling again...");
                continue;
            }

            for (Message message : messages) {
                String body = message.body().trim();

                // Check for termination signal
                if (body.equals("-1")) {
                    System.out.println("\nReceived termination signal (-1). Finishing up.");
                    keepRunning = false;

                    // Delete the termination message from the queue
                    sqs.deleteMessage(DeleteMessageRequest.builder()
                            .queueUrl(QUEUE_URL)
                            .receiptHandle(message.receiptHandle())
                            .build());
                    break;
                }

                // Parse the image index
                int imageIndex;
                try {
                    imageIndex = Integer.parseInt(body);
                } catch (NumberFormatException e) {
                    System.out.println("  Unexpected message: " + body + ", skipping.");
                    continue;
                }

                String imageKey = imageIndex + ".jpg";
                System.out.println("\nProcessing text detection for: " + imageKey);

                // Run Rekognition text detection on this image
                DetectTextRequest textRequest = DetectTextRequest.builder()
                        .image(Image.builder()
                                .s3Object(S3Object.builder()
                                        .bucket(BUCKET)
                                        .name(imageKey)
                                        .build())
                                .build())
                        .build();

                DetectTextResponse textResponse = rekognition.detectText(textRequest);
                List<TextDetection> textDetections = textResponse.textDetections();

                // Collect text that meets our confidence threshold
                // Only look at LINE-level detections to avoid duplicate words
                StringBuilder detectedText = new StringBuilder();
                for (TextDetection detection : textDetections) {
                    if (detection.type() == TextDetectionType.LINE
                            && detection.confidence() >= CONFIDENCE_THRESHOLD) {
                        if (detectedText.length() > 0) {
                            detectedText.append(", ");
                        }
                        detectedText.append(detection.detectedText());
                    }
                }

                // If we found text, this image has BOTH a car and text — add to output
                if (detectedText.length() > 0) {
                    String resultLine = imageKey + ": " + detectedText.toString();
                    output.append(resultLine).append("\n");
                    System.out.println("  -> Text found: " + detectedText);
                } else {
                    System.out.println("  -> No text detected above " + CONFIDENCE_THRESHOLD + "% confidence.");
                }

                // Delete the processed message from the queue so it doesn't get re-read
                sqs.deleteMessage(DeleteMessageRequest.builder()
                        .queueUrl(QUEUE_URL)
                        .receiptHandle(message.receiptHandle())
                        .build());
            }
        }

        // Write the final output file
        try (FileWriter writer = new FileWriter("output.txt")) {
            writer.write(output.toString());
            System.out.println("\nResults written to output.txt:");
            System.out.println(output.toString());
        } catch (IOException e) {
            System.err.println("Error writing output.txt: " + e.getMessage());
        }

        // Clean up
        rekognition.close();
        sqs.close();

        System.out.println("Instance B - Text Recognition finished.");
    }
}