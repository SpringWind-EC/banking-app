BEGIN;

INSERT INTO bankapp.employees VALUES
	(DEFAULT, 'jsmith', 'pbkdf2$210000$jQFGhVGZ6NHQ6nXYZY/BWQ==$C6GEXM6hw0elynTnkHiyTxNBG/WNU55kMXySX0timO8=',
	 'Jordan', 'Smith', 'jordan.smith@bank.example', '2026-11-01 09:00:00'),
	(DEFAULT, 'mgarcia', 'pbkdf2$210000$jQFGhVGZ6NHQ6nXYZY/BWQ==$C6GEXM6hw0elynTnkHiyTxNBG/WNU55kMXySX0timO8=',
	 'Maria', 'Garcia', 'maria.garcia@bank.example', '2026-11-01 09:00:00');

INSERT INTO bankapp.customers VALUES
	(DEFAULT, 'alice', 'pbkdf2$210000$lpxF9S0Pol7usIcK2f9xFQ==$JSHn+JrkUUH/kpZjAFlM7K930vwX6jlPjH5TXkGlAbI=',
	 'Alice', 'Nguyen', 'alice@example.com', '555-0101', '12 Oak Street', '2026-11-01 10:00:00'),
	(DEFAULT, 'bob', 'pbkdf2$210000$lpxF9S0Pol7usIcK2f9xFQ==$JSHn+JrkUUH/kpZjAFlM7K930vwX6jlPjH5TXkGlAbI=',
	 'Bob', 'Okafor', 'bob@example.com', '555-0102', '48 Pine Avenue', '2026-11-01 10:05:00');

-- Accounts 1 and 2 belong to Alice (customer 1), account 3 to Bob (customer 2)
INSERT INTO bankapp.accounts VALUES
	(DEFAULT, 1, 'CHECKING', 1500.00, 'ACTIVE', '2026-11-01 10:10:00'),
	(DEFAULT, 1, 'SAVINGS',  5000.00, 'ACTIVE', '2026-11-01 10:11:00'),
	(DEFAULT, 2, 'CHECKING',  750.00, 'ACTIVE', '2026-11-01 10:12:00');

-- Opening deposits, matching the balances above
INSERT INTO bankapp.transactions VALUES
	(DEFAULT, 1, 'DEPOSIT', 1500.00, 1500.00, NULL, NULL, 'Opening deposit', '2026-11-01 10:10:00'),
	(DEFAULT, 2, 'DEPOSIT', 5000.00, 5000.00, NULL, NULL, 'Opening deposit', '2026-11-01 10:11:00'),
	(DEFAULT, 3, 'DEPOSIT',  750.00,  750.00, NULL, NULL, 'Opening deposit', '2026-11-01 10:12:00');

COMMIT;
