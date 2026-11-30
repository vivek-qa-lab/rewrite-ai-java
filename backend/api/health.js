module.exports = (req, res) => {
  res.setHeader('Cache-Control', 'no-store');
  res.status(process.env.GEMINI_API_KEY ? 200 : 503).json({ ok: !!process.env.GEMINI_API_KEY });
};
