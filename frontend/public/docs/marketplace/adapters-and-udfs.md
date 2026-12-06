# Adapters & UDFs (Marketplace)

The [Adapter Marketplace](/marketplace) lets you discover, inspect, install, and manage certified source and target connectors for your DataShifter pipelines.


## Required Permissions

| Action | Permission |
| :--- | :--- |
| View adapters / UDFs | `adapter:view` / `udf:view` |
| Install / Purchase adapter | `adapter:purchase` |
| Create / Delete custom adapter | `adapter:create` / `adapter:delete` |
| Upload / Delete custom UDF | `udf:create` / `udf:delete` |

## Browsing the Catalog

You can filter and sort connectors in the Marketplace using:

- **Search**: Filter by connector name or description.
- **Role Filter**: `ALL`, `SOURCE`, `TARGET`, or `BIDIRECTIONAL`.
- **Category Tabs**: Filter by category (e.g., `Databases`, `Data Warehouses`, `Streaming`, `Storage`).
- **Sort**: Sort by `popular`, `name`, or `installed`.

## Built-in & Certified Adapters

| Adapter | Category | Role | Protocols |
| --- | --- | --- | --- |
| **PostgreSQL CDC** | Databases | `BIDIRECTIONAL` | `pgoutput`, `wal2json` |
| **Oracle GoldenGate** | Databases | `SOURCE` | `LogMiner`, `XStream API` |
| **Snowflake Streaming** | Data Warehouses | `TARGET` | `Snowpipe Streaming REST`, `Key-Pair Auth` |
| **Apache Kafka** | Streaming | `BIDIRECTIONAL` | `Kafka Protocol 3.x`, `SASL/SCRAM` |
| **Google BigQuery** | Data Warehouses | `TARGET` | `Storage Write API`, `Service Account OAuth2` |
| **Amazon S3 Lake** | Storage | `BIDIRECTIONAL` | `AWS S3 API`, `IAM Role / STS` |
| **MySQL Binlog CDC** | Databases | `SOURCE` | `MySQL Binary Protocol`, `GTID` |

## Inspecting & Installing an Adapter

1. Click any adapter card to open the **Inspector Drawer**.
2. Review the adapter's **Version**, **Author**, **Protocols**, **Features**, and **Required Permissions** (e.g., database replication grants or IAM policies).
3. Click **Install** to enable the adapter for your organization.

> [!NOTE]
> You cannot uninstall an adapter while it is referenced by one or more active pipelines. Remove or update the referencing pipelines first.

## Custom UDFs & Transformations

DataShifter supports custom User-Defined Functions (UDFs) and transform logic inside pipelines to enrich, mask, or reshape records in flight before they reach the target.
