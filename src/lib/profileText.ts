export const firstGrapheme = (value: string) => new Intl.Segmenter("pt-BR", { granularity: "grapheme" }).segment(value)[Symbol.iterator]().next().value?.segment ?? "?";
