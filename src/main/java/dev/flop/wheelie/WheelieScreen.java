package dev.flop.wheelie;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class WheelieScreen extends Screen {
	private static final int[] COLS = {
			0xFFE8453C, 0xFF3B82F6, 0xFFF6B40E, 0xFF22A861,
			0xFFA855F7, 0xFFF97316, 0xFF14B8A6, 0xFFEC4899
	};
	private static final int MAX_OPTIONS = 8;
	private static final int TEX = 256;
	private static final Identifier WHEEL_TEX = Identifier.of(WheelieClient.MOD_ID, "dynamic/wheel");
	private static final Random RNG = new Random();

	private final WheelieConfig cfg = WheelieConfig.get();

	// ---------- 1-5 state (kept across re-inits) ----------
	private static long revealStart = -1;
	private static int picked = -1, winner = -1;
	private static final String[] backs = new String[5];
	private static boolean winSoundPlayed;
	private int sqX0, sqY0, sqSize, sqGap;
	private int lab1X, lab2X, labY;

	// ---------- wheel state ----------
	private static double rot = 0;
	private boolean spinning;
	private long spinStart;
	private double spinFrom, spinTo;
	private int pickSlice;
	private static String result = "";
	private int lastTickSlice = -1;
	private List<WheelieConfig.Option> sliceOpts = new ArrayList<>();
	private int[] sliceCols = new int[0];
	private boolean texDirty = true;
	private NativeImageBackedTexture texture;
	private int wheelCx, wheelCy, wheelR, listX, listTop;

	private final List<ButtonWidget> removeButtons = new ArrayList<>();
	private ButtonWidget addButton, spinButton;

	public WheelieScreen() {
		super(Text.literal("Wheelie"));
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	private boolean wheelMode() {
		return "wheel".equals(cfg.mode);
	}

	private static long now() {
		return Util.getMeasuringTimeMs();
	}

	// =====================================================================
	// init
	// =====================================================================

	@Override
	protected void init() {
		int tw = 50;
		ButtonWidget wheelTab = ButtonWidget.builder(Text.literal("Wheel"), b -> setMode("wheel"))
				.dimensions(width / 2 - tw - 2, 8, tw, 20).build();
		ButtonWidget sqTab = ButtonWidget.builder(Text.literal("1-5"), b -> setMode("squares"))
				.dimensions(width / 2 + 2, 8, tw, 20).build();
		wheelTab.active = !wheelMode();
		sqTab.active = wheelMode();
		addDrawableChild(wheelTab);
		addDrawableChild(sqTab);

		if (wheelMode()) initWheel();
		else initSquares();
	}

	private void setMode(String m) {
		if (spinning) return;
		cfg.mode = m;
		WheelieConfig.save();
		clearAndInit();
	}

	private void initSquares() {
		sqGap = 10;
		sqSize = Math.max(24, Math.min(64, (width - 40 - 4 * sqGap) / 5));
		if (sqSize % 2 == 1) sqSize--;
		int total = sqSize * 5 + sqGap * 4;
		sqX0 = (width - total) / 2;
		sqY0 = height / 2 - sqSize / 2 - 14;

		for (int i = 0; i < 5; i++) {
			final int idx = i;
			addDrawableChild(ButtonWidget.builder(Text.literal(String.valueOf(i + 1)), b -> choose(idx))
					.dimensions(sqX0 + i * (sqSize + sqGap), sqY0, sqSize, sqSize).build());
		}

		String l1 = "Correct prize", l2 = "Incorrect prize";
		int w1 = textRenderer.getWidth(l1), w2 = textRenderer.getWidth(l2);
		int fw = 50, rw = 60;
		int rowW = w1 + 4 + fw + 12 + w2 + 4 + fw + 12 + rw;
		int x = (width - rowW) / 2;
		labY = sqY0 + sqSize + 24;

		lab1X = x;
		x += w1 + 4;
		TextFieldWidget cp = new TextFieldWidget(textRenderer, x, labY, fw, 20, Text.literal(l1));
		cp.setMaxLength(12);
		cp.setText(cfg.correctPrize);
		cp.setChangedListener(s -> cfg.correctPrize = s);
		addDrawableChild(cp);
		x += fw + 12;

		lab2X = x;
		x += w2 + 4;
		TextFieldWidget ip = new TextFieldWidget(textRenderer, x, labY, fw, 20, Text.literal(l2));
		ip.setMaxLength(12);
		ip.setText(cfg.incorrectPrize);
		ip.setChangedListener(s -> cfg.incorrectPrize = s);
		addDrawableChild(ip);
		x += fw + 12;

		addDrawableChild(ButtonWidget.builder(Text.literal("Restart"), b -> resetSquares())
				.dimensions(x, labY, rw, 20).build());
	}

	private void initWheel() {
		removeButtons.clear();
		int listW = 160;
		int avail = height - 36;
		wheelR = Math.min(95, (avail - 30) / 2);
		wheelR = Math.min(wheelR, (width - listW - 40) / 2);
		wheelR = Math.max(40, wheelR);

		int total = wheelR * 2 + 28 + listW;
		int left = (width - total) / 2;
		int contentH = wheelR * 2 + 22;
		int top = 36 + Math.max(0, (avail - contentH) / 2);
		wheelCx = left + wheelR;
		wheelCy = top + wheelR;
		listX = left + wheelR * 2 + 28;

		int listH = 12 + cfg.options.size() * 22 + 24;
		listTop = 36 + Math.max(0, (avail - listH) / 2);

		for (int i = 0; i < cfg.options.size(); i++) {
			final WheelieConfig.Option o = cfg.options.get(i);
			final int idx = i;
			int y = listTop + 12 + i * 22;

			TextFieldWidget name = new TextFieldWidget(textRenderer, listX + 12, y, 90, 20, Text.literal("Option " + (i + 1)));
			name.setMaxLength(24);
			name.setText(o.name);
			name.setChangedListener(s -> o.name = s);
			addDrawableChild(name);

			TextFieldWidget count = new TextFieldWidget(textRenderer, listX + 106, y, 28, 20, Text.literal("Amount"));
			count.setMaxLength(2);
			count.setText(String.valueOf(o.count));
			count.setTextPredicate(s -> s.matches("\\d{0,2}"));
			count.setChangedListener(s -> {
				try {
					o.count = s.isEmpty() ? 0 : Integer.parseInt(s);
				} catch (NumberFormatException e) {
					o.count = 0;
				}
				texDirty = true;
			});
			addDrawableChild(count);

			ButtonWidget rm = ButtonWidget.builder(Text.literal("x"), b -> {
				if (spinning || cfg.options.size() <= 2) return;
				cfg.options.remove(idx);
				texDirty = true;
				clearAndInit();
			}).dimensions(listX + 138, y, 20, 20).build();
			rm.active = cfg.options.size() > 2;
			removeButtons.add(rm);
			addDrawableChild(rm);
		}

		int by = listTop + 12 + cfg.options.size() * 22 + 2;
		addButton = ButtonWidget.builder(Text.literal("+ Add option"), b -> {
			if (spinning || cfg.options.size() >= MAX_OPTIONS) return;
			cfg.options.add(new WheelieConfig.Option("Option " + (cfg.options.size() + 1), 1));
			texDirty = true;
			clearAndInit();
		}).dimensions(listX + 12, by, 80, 20).build();
		addButton.active = cfg.options.size() < MAX_OPTIONS;
		addDrawableChild(addButton);

		spinButton = ButtonWidget.builder(Text.literal("Spin"), b -> spin())
				.dimensions(listX + 96, by, 62, 20).build();
		addDrawableChild(spinButton);

		if (texture == null) {
			texture = new NativeImageBackedTexture(() -> "wheelie_wheel", new NativeImage(TEX, TEX, true));
			MinecraftClient.getInstance().getTextureManager().registerTexture(WHEEL_TEX, texture);
			texDirty = true;
		}
	}

	// =====================================================================
	// 1-5 logic
	// =====================================================================

	private void choose(int i) {
		if (revealStart >= 0) {
			if (now() - revealStart < 1100) return;
			resetSquares();
			return;
		}
		winner = RNG.nextInt(5);
		picked = i;
		String c = cfg.correctPrize.isBlank() ? "5M" : cfg.correctPrize.trim();
		String w = cfg.incorrectPrize.isBlank() ? "1M" : cfg.incorrectPrize.trim();
		for (int k = 0; k < 5; k++) backs[k] = k == winner ? c + "!" : w;
		winSoundPlayed = false;
		revealStart = now();
	}

	private void resetSquares() {
		if (revealStart >= 0 && now() - revealStart < 1100) return;
		revealStart = -1;
		picked = -1;
		winner = -1;
	}

	private int flipDelay(int i) {
		if (i == picked) return 0;
		int order = 0;
		for (int k = 0; k < i; k++) if (k != picked) order++;
		return 400 + (order + 1) * 110;
	}

	// =====================================================================
	// wheel logic
	// =====================================================================

	private void rebuildSlices() {
		List<WheelieConfig.Option> out = new ArrayList<>();
		List<Integer> cols = new ArrayList<>();
		int n = cfg.options.size();
		int[] left = new int[n];
		for (int i = 0; i < n; i++) left[i] = Math.max(0, Math.min(50, cfg.options.get(i).count));
		boolean more = true;
		while (more) {
			more = false;
			for (int i = 0; i < n; i++) {
				if (left[i] > 0) {
					out.add(cfg.options.get(i));
					cols.add(COLS[i % COLS.length]);
					left[i]--;
					more = true;
				}
			}
		}
		sliceOpts = out;
		sliceCols = cols.stream().mapToInt(Integer::intValue).toArray();
	}

	private void redrawTexture() {
		rebuildSlices();
		NativeImage img = texture.getImage();
		if (img == null) return;
		int N = sliceOpts.size();
		double a = N == 0 ? 0 : Math.PI * 2 / N;
		double c = (TEX - 1) / 2.0, r = TEX / 2.0 - 2;
		for (int y = 0; y < TEX; y++) {
			for (int x = 0; x < TEX; x++) {
				double dx = x - c, dy = y - c, d = Math.sqrt(dx * dx + dy * dy);
				int col;
				if (d > r) col = 0x00000000;
				else if (d > r - 4) col = 0xFF111111;
				else if (d < 14) col = 0xFF111111;
				else if (d < 19) col = 0xFFFFFFFF;
				else if (N == 0) col = 0xFF2A2A2A;
				else {
					double ang = Math.atan2(dy, dx);
					if (ang < 0) ang += Math.PI * 2;
					int k = Math.min(N - 1, (int) (ang / a));
					double frac = ang - k * a;
					double edge = Math.min(frac, a - frac) * d;
					col = (N > 1 && edge < 1.2) ? 0xFF111111 : sliceCols[k];
				}
				img.setColorArgb(x, y, col);
			}
		}
		texture.upload();
		texDirty = false;
	}

	private void spin() {
		if (spinning) return;
		if (texDirty) redrawTexture();
		int N = sliceOpts.size();
		if (N == 0) return;
		double a = Math.PI * 2 / N;
		pickSlice = RNG.nextInt(N);
		double jitter = (RNG.nextDouble() - 0.5) * a * 0.7;
		// Pointer sits at angle 0 (right side). Want rot + pick*a + a/2 + jitter == 0 (mod 2pi).
		double target = -(pickSlice * a + a / 2 + jitter);
		double base = rot % (Math.PI * 2);
		target = rot - base + target - Math.PI * 2 * (6 + RNG.nextInt(3));
		if (target > rot - Math.PI * 2 * 5) target -= Math.PI * 2;
		spinFrom = rot;
		spinTo = target;
		spinStart = now();
		spinning = true;
		result = "";
		lastTickSlice = sliceUnderPointer();
		setListActive(false);
	}

	private int sliceUnderPointer() {
		int N = sliceOpts.size();
		if (N == 0) return -1;
		double a = Math.PI * 2 / N;
		return Math.floorMod((int) Math.floor(-rot / a), N);
	}

	private void setListActive(boolean on) {
		for (ButtonWidget b : removeButtons) b.active = on && cfg.options.size() > 2;
		if (addButton != null) addButton.active = on && cfg.options.size() < MAX_OPTIONS;
		if (spinButton != null) spinButton.active = on;
	}

	private void updateSpin() {
		if (!spinning) return;
		double p = Math.min(1.0, (now() - spinStart) / 5200.0);
		double e = 1 - Math.pow(1 - p, 4);
		rot = spinFrom + (spinTo - spinFrom) * e;

		int s = sliceUnderPointer();
		if (s != lastTickSlice) {
			lastTickSlice = s;
			play(SoundEvents.BLOCK_NOTE_BLOCK_HAT.value(), 0.6f, 1.8f);
		}
		if (p >= 1.0) {
			spinning = false;
			WheelieConfig.Option o = sliceOpts.get(pickSlice);
			result = (o.name == null || o.name.isBlank() ? "?" : o.name.trim()) + "!";
			play(SoundEvents.ENTITY_PLAYER_LEVELUP, 0.8f, 1.0f);
			setListActive(true);
		}
	}

	private static void play(SoundEvent sound, float volume, float pitch) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player != null) mc.player.playSound(sound, volume, pitch);
	}

	// =====================================================================
	// input
	// =====================================================================

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (wheelMode() && click.button() == 0) {
			double dx = click.x() - wheelCx, dy = click.y() - wheelCy;
			if (dx * dx + dy * dy <= (double) wheelR * wheelR) {
				spin();
				return true;
			}
		}
		return super.mouseClicked(click, doubled);
	}

	// =====================================================================
	// render
	// =====================================================================

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		super.render(ctx, mouseX, mouseY, delta);
		if (wheelMode()) renderWheel(ctx);
		else renderSquares(ctx, mouseX, mouseY);
	}

	private void renderSquares(DrawContext ctx, int mouseX, int mouseY) {
		long t = revealStart >= 0 ? now() - revealStart : -1;
		Matrix3x2fStack m = ctx.getMatrices();
		int s = sqSize, h = s / 2;

		for (int i = 0; i < 5; i++) {
			int x = sqX0 + i * (s + sqGap), y = sqY0;
			float p = 0;
			if (t >= 0) p = Math.max(0, Math.min(1, (t - flipDelay(i)) / 300f));
			boolean back = p >= 0.5f;
			float sx = (float) Math.abs(Math.cos(p * Math.PI));

			if (i == winner && back && i == picked && !winSoundPlayed) {
				winSoundPlayed = true;
				play(SoundEvents.ENTITY_PLAYER_LEVELUP, 0.8f, 1.0f);
			}

			if (t >= 0 && i == picked) {
				int o = 4, b = 2, c = 0xFFFFFFFF;
				ctx.fill(x - o - b, y - o - b, x + s + o + b, y - o, c);
				ctx.fill(x - o - b, y + s + o, x + s + o + b, y + s + o + b, c);
				ctx.fill(x - o - b, y - o, x - o, y + s + o, c);
				ctx.fill(x + s + o, y - o, x + s + o + b, y + s + o, c);
			}

			m.pushMatrix();
			m.translate(x + h, y + h);
			m.scale(Math.max(sx, 0.02f), 1f);
			ctx.fill(-h, -h, h, h, 0xFF000000);
			if (!back) {
				boolean hover = t < 0 && mouseX >= x && mouseX < x + s && mouseY >= y && mouseY < y + s;
				ctx.fill(-h + 2, -h + 2, h - 2, h - 2, 0xFF222222);
				ctx.fill(-h + 2, -h + 2, h - 4, h - 4, 0xFF555555);
				ctx.fill(-h + 4, -h + 4, h - 4, h - 4, hover ? 0xFF474747 : 0xFF3A3A3A);
				String num = String.valueOf(i + 1);
				float ts = Math.max(1f, s / 24f);
				m.pushMatrix();
				m.scale(ts, ts);
				ctx.drawText(textRenderer, num, -textRenderer.getWidth(num) / 2 + 1, -4, 0xFFFFFFFF, true);
				m.popMatrix();
			} else {
				boolean win = i == winner;
				ctx.fill(-h + 2, -h + 2, h - 2, h - 2, win ? 0xFFFFD23F : 0xFF262626);
				String txt = backs[i] == null ? "" : backs[i];
				int tw = Math.max(1, textRenderer.getWidth(txt));
				float ts = Math.min(2f, (s - 10f) / tw);
				m.pushMatrix();
				m.scale(ts, ts);
				ctx.drawText(textRenderer, txt, -tw / 2, -4, win ? 0xFF3A2A00 : 0xFF999999, !win);
				m.popMatrix();
			}
			m.popMatrix();
		}

		ctx.drawText(textRenderer, "Correct prize", lab1X, labY + 6, 0xFF999999, false);
		ctx.drawText(textRenderer, "Incorrect prize", lab2X, labY + 6, 0xFF999999, false);
	}

	private void renderWheel(DrawContext ctx) {
		if (texDirty && !spinning) redrawTexture();
		updateSpin();
		Matrix3x2fStack m = ctx.getMatrices();
		int N = sliceOpts.size();

		// wheel
		m.pushMatrix();
		m.translate(wheelCx, wheelCy);
		m.rotate((float) rot);
		float sc = wheelR * 2f / TEX;
		m.scale(sc, sc);
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, WHEEL_TEX, -TEX / 2, -TEX / 2, 0f, 0f, TEX, TEX, TEX, TEX);
		m.popMatrix();

		// labels
		if (N > 0) {
			double a = Math.PI * 2 / N;
			float ts = (float) Math.max(0.6, Math.min(1.5, wheelR * a * 0.55 / 9.0));
			int maxW = (int) ((wheelR - 26) / ts);
			for (int k = 0; k < N; k++) {
				String label = sliceOpts.get(k).name == null ? "" : sliceOpts.get(k).name;
				label = textRenderer.trimToWidth(label, maxW);
				m.pushMatrix();
				m.translate(wheelCx, wheelCy);
				m.rotate((float) (rot + k * a + a / 2));
				m.translate(wheelR - 8, 0);
				m.scale(ts, ts);
				ctx.drawText(textRenderer, label, -textRenderer.getWidth(label), -4, 0xFFFFFFFF, true);
				m.popMatrix();
			}
		} else {
			String msg = "Set an amount";
			ctx.drawText(textRenderer, msg, wheelCx - textRenderer.getWidth(msg) / 2, wheelCy - 30, 0xFF999999, false);
		}

		// pointer on the right, tip pointing left into the wheel
		int px = wheelCx + wheelR - 10, py = wheelCy;
		for (int dy = -9; dy <= 9; dy++) {
			int ad = Math.abs(dy);
			ctx.fill(px + 2 * ad - 1, py + dy + 1, px + 20, py + dy + 2, 0xAA000000);
		}
		for (int dy = -8; dy <= 8; dy++) {
			int ad = Math.abs(dy);
			ctx.fill(px + 2 * ad, py + dy, px + 18, py + dy + 1, 0xFFFFFFFF);
		}

		// result
		if (!result.isEmpty()) {
			m.pushMatrix();
			m.translate(wheelCx, wheelCy + wheelR + 6);
			m.scale(2f, 2f);
			ctx.drawText(textRenderer, result, -textRenderer.getWidth(result) / 2, 0, 0xFFFFD23F, true);
			m.popMatrix();
		}

		// list header + swatches
		ctx.drawText(textRenderer, "Option", listX + 12, listTop, 0xFF888888, false);
		ctx.drawText(textRenderer, "Amount", listX + 102, listTop, 0xFF888888, false);
		for (int i = 0; i < cfg.options.size(); i++) {
			int y = listTop + 12 + i * 22;
			ctx.fill(listX, y + 6, listX + 8, y + 14, COLS[i % COLS.length]);
		}
	}

	@Override
	public void removed() {
		WheelieConfig.save();
		if (texture != null) {
			MinecraftClient.getInstance().getTextureManager().destroyTexture(WHEEL_TEX);
			texture = null;
		}
		super.removed();
	}
}
