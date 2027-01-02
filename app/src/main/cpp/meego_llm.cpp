// Pont JNI entre MeegoLlm.kt et llama.cpp : charger un modèle GGUF,
// répondre à un prompt morceau par morceau, libérer le moteur.
// Mécanisme repris de l'IA embarquée de Tessel (sylvmrtn/tessel, GPL-3.0),
// réimplémenté pour Meego Update ; llama.cpp est sous licence MIT.
#include <jni.h>
#include <string>
#include <vector>
#include <android/log.h>
#include "llama.h"
#include "ggml-backend.h"

namespace {
struct Engine {
    llama_model *model;
    llama_context *ctx;
    llama_sampler *smpl;
    const llama_vocab *vocab;
    int n_batch;
    std::vector<llama_token> past; // déjà dans la mémoire, pour ne relire que la nouveauté
};

void quiet(ggml_log_level level, const char *text, void *) {
    if (level >= GGML_LOG_LEVEL_WARN) __android_log_write(ANDROID_LOG_WARN, "MeegoLlm", text);
}

// Longueur du préfixe en caractères UTF-8 entiers (un token peut couper un accent).
size_t whole(const std::string &s) {
    size_t i = s.size(), back = 0;
    while (i > 0 && back < 4) {
        unsigned char c = s[i - 1];
        if ((c & 0xC0) != 0x80) {
            size_t need = c < 0x80 ? 1 : (c >> 5) == 6 ? 2 : (c >> 4) == 14 ? 3 : 4;
            return back + 1 >= need ? s.size() : i - 1;
        }
        i--; back++;
    }
    return s.size();
}

bool decode(Engine *e, llama_batch_ext *batch, const llama_token *t, int n, llama_pos pos, bool last_logits) {
    llama_batch_ext_clear(batch);
    for (int i = 0; i < n; i++) {
        int idx = llama_batch_ext_add_token(batch, 0, t[i]);
        llama_pos p = pos + i;
        llama_batch_ext_set_pos(batch, idx, &p);
    }
    if (last_logits) llama_batch_ext_set_output_logits(batch, n - 1, true);
    return llama_process(e->ctx, LLAMA_PROCESS_TYPE_DECODE, batch) == 0;
}
} // namespace

extern "C" {

JNIEXPORT void JNICALL Java_com_amiigo_harmattan_MeegoLlm_init(JNIEnv *env, jclass, jstring dir) {
    llama_log_set(quiet, nullptr);
    const char *d = env->GetStringUTFChars(dir, nullptr);
    ggml_backend_load_all_from_path(d); // la variante CPU que ce téléphone exécute le mieux
    env->ReleaseStringUTFChars(dir, d);
    llama_backend_init();
}

JNIEXPORT jlong JNICALL Java_com_amiigo_harmattan_MeegoLlm_load(JNIEnv *env, jclass, jstring path, jint threads, jint n_ctx) {
    const char *p = env->GetStringUTFChars(path, nullptr);
    llama_model_params mp = llama_model_default_params();
    mp.n_gpu_layers = 0;
    mp.load_mode = LLAMA_LOAD_MODE_MMAP; // mappé, pas copié : tient à côté des applications
    mp.use_extra_bufts = false; // pas de copie repackée des poids en mémoire
    llama_model *model = llama_model_load_from_file(p, mp);
    env->ReleaseStringUTFChars(path, p);
    if (!model) return 0;
    llama_context_params cp = llama_context_default_params();
    cp.n_ctx = n_ctx;
    cp.n_batch = 512;
    cp.n_threads = threads;
    cp.n_threads_batch = threads;
    llama_context *ctx = llama_init_from_model(model, cp);
    if (!ctx) { llama_model_free(model); return 0; }
    llama_sampler *s = llama_sampler_chain_init(llama_sampler_chain_default_params());
    llama_sampler_chain_add(s, llama_sampler_init_top_k(40));
    llama_sampler_chain_add(s, llama_sampler_init_top_p(0.9f, 1));
    llama_sampler_chain_add(s, llama_sampler_init_temp(0.3f)); // au-dessus, un petit modèle invente
    llama_sampler_chain_add(s, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
    return reinterpret_cast<jlong>(new Engine{model, ctx, s, llama_model_get_vocab(model), 512});
}

// Répond au prompt (déjà au format chat du modèle), morceau par morceau via
// sink.piece(byte[]) ; sink renvoie false pour arrêter. 0, ou code négatif.
JNIEXPORT jint JNICALL Java_com_amiigo_harmattan_MeegoLlm_generate(JNIEnv *env, jclass, jlong h, jstring prompt, jint max_tokens, jobject sink) {
    auto *e = reinterpret_cast<Engine *>(h);
    jmethodID piece = env->GetMethodID(env->GetObjectClass(sink), "piece", "([B)Z");
    const char *pc = env->GetStringUTFChars(prompt, nullptr);
    std::string text(pc);
    env->ReleaseStringUTFChars(prompt, pc);

    int n = -llama_tokenize(e->vocab, text.c_str(), text.size(), nullptr, 0, true, true);
    std::vector<llama_token> tokens(n);
    if (llama_tokenize(e->vocab, text.c_str(), text.size(), tokens.data(), n, true, true) < 0) return -1;
    int room = (int) llama_n_ctx(e->ctx) - max_tokens;
    if (n > room) return -2; // conversation plus longue que ce que le modèle tient

    llama_memory_t mem = llama_get_memory(e->ctx);
    int same = 0;
    while (same < (int) e->past.size() && same < n - 1 && e->past[same] == tokens[same]) same++;
    if (!llama_memory_seq_rm(mem, 0, same, -1)) { llama_memory_clear(mem, true); same = 0; }
    e->past.assign(tokens.begin(), tokens.begin() + same);
    llama_sampler_reset(e->smpl);
    llama_batch_ext *batch = llama_batch_ext_init(e->ctx);
    int pos = same;
    for (int i = same; i < n; i += e->n_batch) {
        int k = std::min(e->n_batch, n - i);
        if (!decode(e, batch, tokens.data() + i, k, pos, i + k == n)) { llama_batch_ext_free(batch); e->past.clear(); llama_memory_clear(mem, true); return -3; }
        pos += k;
    }
    e->past.assign(tokens.begin(), tokens.end());
    std::string pending;
    int code = 0;
    for (int t = 0; t < max_tokens; t++) {
        llama_token id = llama_sampler_sample(e->smpl, e->ctx, -1);
        if (llama_vocab_is_eog(e->vocab, id)) break;
        char buf[256];
        int len = llama_token_to_piece(e->vocab, id, buf, sizeof(buf), 0, false);
        if (len > 0) pending.append(buf, len);
        size_t ok = whole(pending);
        if (ok > 0) {
            jbyteArray b = env->NewByteArray((jsize) ok);
            env->SetByteArrayRegion(b, 0, (jsize) ok, reinterpret_cast<const jbyte *>(pending.data()));
            bool go = env->CallBooleanMethod(sink, piece, b);
            env->DeleteLocalRef(b);
            pending.erase(0, ok);
            if (!go) break;
        }
        if (!decode(e, batch, &id, 1, pos++, true)) { code = -3; e->past.clear(); llama_memory_clear(mem, true); break; }
        e->past.push_back(id);
    }
    llama_batch_ext_free(batch);
    return code;
}

JNIEXPORT void JNICALL Java_com_amiigo_harmattan_MeegoLlm_free(JNIEnv *, jclass, jlong h) {
    auto *e = reinterpret_cast<Engine *>(h);
    if (!e) return;
    llama_sampler_free(e->smpl);
    llama_free(e->ctx);
    llama_model_free(e->model);
    delete e;
}
}
