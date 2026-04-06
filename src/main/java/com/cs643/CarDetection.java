package com.cs643;

import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.rekognition.RekognitionClient;
import software.amazon.awssdk.services.rekognition.model.*;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.*;
import java.util.List;

public class CarDetection {

    private static final String QUEUE_URL = "https://sqs.us-east-1.amazonaws.com/590183718825/car-image-queue";

    private static final String BUCKET = "cs643-njit-project1";

    private static final float CONFIDENCE_THRESHOLD = 80.0f;

    private static final Region REGION = Region.US_EAST_1;

    public static void main(String[] args) {

        // Create the AWS service clients
        // They automatically pick up credentials from ~/.aws/credentials
        RekognitionClient rekognition = RekognitionClient.builder()
                .region(REGION)
                .build();

        SqsClient sqs = SqsClient.builder()
                .region(REGION)
                .build();

        System.out.println("Instance A - Car Detection started.");
        System.out.println("Reading images from S3 bucket: " + BUCKET);

        // Loop through all 10 images in the bucket (1.jpg to 10.jpg)
        for (int i = 1; i <= 10; i++) {
            String imageKey = i + ".jpg";
            System.out.println("\nProcessing: " + imageKey);

            // Tell Rekognition to analyze this image directly from S3
            DetectLabelsRequest request = DetectLabelsRequest.builder()
                    .image(Image.builder()
                            .s3Object(S3Object.builder()
                                    .bucket(BUCKET)
                                    .name(imageKey)
                                    .build())
                            .build())
                    .maxLabels(10)           // Only return up to 10 labels
                    .minConfidence(CONFIDENCE_THRESHOLD)  // Only labels above 80%
                    .build();

            // Send the request and get back a list of detected labels
            DetectLabelsResponse response = rekognition.detectLabels(request);
            List<Label> labels = response.labels();

            // Check if any of the labels indicate a car
            boolean carDetected = false;
            for (Label label : labels) {
                String name = label.name().toLowerCase();
                // Rekognition might return "Car", "Automobile", etc.
                if (name.equals("car") || name.equals("automobile") || name.equals("vehicle")) {
                    carDetected = true;
                    System.out.println("  -> CAR DETECTED (" + label.name()
                            + ", confidence: " + String.format("%.1f", label.confidence()) + "%)");
                    break;
                }
            }

            // If a car was found, send the image index to SQS for Instance B
            if (carDetected) {
                sqs.sendMessage(SendMessageRequest.builder()
                        .queueUrl(QUEUE_URL)
                        .messageBody(String.valueOf(i))  // Just send the number, e.g. "2"
                        .build());
                System.out.println("  -> Sent index " + i + " to SQS");
            } else {
                System.out.println("  -> No car detected, skipping.");
            }
        }

        // All images processed - send the termination signal (-1)
        // This tells Instance B that no more images are coming
        sqs.sendMessage(SendMessageRequest.builder()
                .queueUrl(QUEUE_URL)
                .messageBody("-1")
                .build());
        System.out.println("\nAll images processed. Sent termination signal (-1) to SQS.");

        // Clean up
        rekognition.close();
        sqs.close();

        System.out.println("Instance A - Car Detection finished.");
    }
}