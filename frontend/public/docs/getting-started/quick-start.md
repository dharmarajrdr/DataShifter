# Quick Start Guide

Get your first data migration pipeline and DAG workflow running in DataShifter in five steps.

## Step 1: Sign In
1. Open the DataShifter UI at `http://localhost:3000`.
2. Sign in with your workspace credentials (or register a new account if enabled).

## Step 2: Create Source & Target Connections
1. Navigate to **Connections** in the left sidebar.
2. Click **New Connection** and select your adapter type (e.g., **PostgreSQL**, **Oracle**, **Kafka**, or **Filesystem**).
3. Enter the host, port, database/service name, and credentials.
4. Click **Test Connection** to verify network reachability and authentication, then save.
5. Repeat for your target destination.

## Step 3: Build a Pipeline
1. Navigate to **Pipelines** and click **Create Pipeline**.
2. Select your **Source Connection** and **Target Connection**.
3. Choose the execution mode (**Batch** or **Streaming CDC**).
4. Configure table/topic selection and map source columns to target columns. DataShifter validates non-nullable target columns before saving.
5. Save the pipeline.

## Step 4: Orchestrate in a Workflow (Optional)
1. Navigate to **Workflows** to open the visual DAG canvas.
2. Drag your saved pipelines onto the canvas and connect them in series or parallel.
3. DataShifter automatically checks for circular dependencies (topological cycle prevention).
4. Save the workflow.

## Step 5: Run & Monitor
1. Click **Run** on your pipeline or workflow.
2. Open **Monitor** to watch real-time throughput, record counts, and lag metrics streamed via Server-Sent Events (SSE).
3. If any node fails, click **Ask Beetel** for AI-powered root-cause analysis and remediation steps.
