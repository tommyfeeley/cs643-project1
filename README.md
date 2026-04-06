# AWS Image Recognition Pipeline

## CS 643: Cloud Computing, Project 1

## Tommy Feeley - TJF23

An image recognition pipeline built on AWS that uses two EC2 instances working in parallel to detect cars in images and extract text from them. The pipeline uses S3, SQS, and Amazon Rekognition.

---

## Architecture

```
┌──────────────┐         ┌─────────┐     ┌──────────────┐
│EC2 Instance A│────▶    │   SQS   │────▶│EC2 Instance B│
│(Car Detection│         │  Queue  │     │(Text Recognition)│
└──────┬───────┘         └─────────┘     └──────┬───────┘
       │                                         │
       ▼                                         ▼
┌─────────────┐                          ┌─────────────┐
│     S3      │                          │ output.txt  │
│  (10 images)│                          │ (results)   │
└─────────────┘                          └─────────────┘
       │                                         ▲
       │         ┌─────────────┐                 │
       └────────▶│ Rekognition │─────────────────┘
                 └─────────────┘
```

**Instance A** reads 10 images from an S3 bucket, then uses Amazon Rekognition to detect whether each image contains a car (with at least 80% confidence). If a car is found, the image index is sent to an SQS queue. After processing all images, a termination signal (-1) is sent.

**Instance B** continuously polls the SQS queue. For each image index received, it downloads the image from S3 and runs Rekognition text detection (with at least 80% confidence). When the termination signal arrives, it writes output.txt containing the indexes of images that have both a car and text, along with the detected text.

Both instances run in parallel — Instance B processes images as soon as Instance A identifies them as containing cars.

---

## Demo

[YouTube Demo](https://youtu.be/85Ke8ft6Kjs)

---

## AWS Services Used

- **Amazon EC2** — 2 `t3.micro` instances running Amazon Linux 2023
- **Amazon S3** — Public bucket (`cs643-njit-project1`) containing 10 test images
- **Amazon SQS** — Standard queue for passing image indexes between instances
- **Amazon Rekognition** — `DetectLabels` for car detection, `DetectText` for text extraction

---

## Project Structure

```
├── pom.xml                                    # Maven config with AWS SDK v2 dependencies
├── README.md
└── src/
    └── main/
        └── java/
            └── com/
                └── cs643/
                    ├── CarDetection.java      # Instance A - car detection
                    └── TextRecognition.java   # Instance B - text recognition
```

---

## Prerequisites

- AWS Academy Learner Lab account
- Two EC2 instances (Amazon Linux 2023, `t3.micro`)
- Java 17 (Amazon Corretto)
- Apache Maven
- An SQS queue created in the AWS Console

---

## Setup and Running

### 1. Launch EC2 Instances
- Launch two `t3.micro` instances with Amazon Linux 2023 AMI
- Use the `vockey` key pair
- Configure the security group to allow SSH (port 22), HTTP (80), and HTTPS (443) from your IP only
### 2. Install Java and Maven on Both Instances
```bash
sudo yum install -y java-17-amazon-corretto-devel maven
```
### 3. Configure AWS Credentials on Both Instances
Get temporary credentials from AWS Learner Lab, and paste them into `~/.aws/credentials` on each instance:
```
[default]
aws_access_key_id=YOUR_ACCESS_KEY
aws_secret_access_key=YOUR_SECRET_KEY
aws_session_token=YOUR_SESSION_TOKEN
```
Set the region in `~/.aws/config`:
```
[default]
region=us-east-1
```

### 4. Create the SQS Queue
In the AWS Console, go to SQS, Create queue, Standard queue. Copy the queue URL.

### 5. Update the Queue URL in the Code
In both `CarDetection.java` and `TextRecognition.java`, replace `YOUR_SQS_QUEUE_URL_HERE` with your actual SQS queue URL.

### 6. Build the Project (on Both Instances)
```bash
cd ~/project1
mvn clean package
```

### 7. Run the Pipeline
Start Instance B first (it will poll and wait for messages):
```bash
java -cp target/project1-1.0.jar com.cs643.TextRecognition
```
Then start Instance A:
```bash
java -cp target/project1-1.0.jar com.cs643.CarDetection
```

### 8. View Results
Once both finish, check the output on Instance B:
```bash
cat output.txt
```

---

## Sample Output

```
Processing: 1.jpg
 -> CAR DETECTED (Car, confidence 99.0%)
 -> Sending index 1 to SQS
Processing: 2.jpg
 -> CAR DETECTED (Car, confidence 85.9%)
 -> Sending index 2 to SQS
Processing 3.jpg:
 -> No car detected, skipping.
All images processed. Sent termination signal (-1) to SQS.
Instance A - Car detection finished

Processing text detectiong for: 1.jpg:
 -> Text found: $ BR8167
Processing text detection for: 2.jpg:
 -> No text detected above 80% confidence.
Processing text detection for: 3.jpg:
 -> Text found: 45, P, P, 11:50, 85%, PARKING
Receieved termination signal (-1). Finishing up.

Results written to output.txt:
1.jpg: $ BR8167
3.jpg: 45, P, P, 11:50, 85%, PARKING

Instance B - Text Recognition finished.
```

*(Actual output will vary based on Rekognition's analysis of the images.)*

---

## AI Copilot Usage

Claude was used as an AI programming assistant throughout this project. It helped with:

- Helping to write the initial Java code for both `CarDetection.java` and `TextRecognition.java`
- Configuring the Maven `pom.xml` with the correct AWS SDK v2 dependencies and shade plugin
- Debugging compilation errors
- Creating documentation and the cloud environment setup guide

Claude was very useful for getting a good foundation setup for this lab, and especially useful for debugging. There seems to often be very small issues when working with the cloud and having an AI assistant seems to optimize debugging very well. 
