-- Optional price block on a home offer: a struck-through original price, the offer price, a label and a footnote.
ALTER TABLE offers ADD COLUMN original_price NUMERIC(10, 2);
ALTER TABLE offers ADD COLUMN price NUMERIC(10, 2);
ALTER TABLE offers ADD COLUMN price_label VARCHAR(40);
ALTER TABLE offers ADD COLUMN footnote VARCHAR(100);
